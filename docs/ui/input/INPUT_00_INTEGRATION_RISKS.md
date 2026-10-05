# INPUT-00: Integration Risks & Safeguards Report (Refactored)

## 1. Executive Summary
This document identifies integration boundaries, technical risks, architectural safeguards, and concrete next-phase recommendations for implementing the **Advanced Input Modal Workspace** across Graph and CPU features in **Algorithm Studio (AlgoVisual)**.

---

## 2. Protected Contracts Safeguard Mapping

All implementation phases (`INPUT-01` through `INPUT-06`) must strictly respect the protected contracts established in `12_PROTECTED_CONTRACTS.md`:

| Protected Contract | Audit Finding & Preservation Directive | Risk Mitigation Strategy |
| :--- | :--- | :--- |
| **1. Local Simulation Semantics** | `DemoAlgorithmAdapter` handles local processing without backend sockets. | Advanced Input Modals must normalize data on the client side into `GraphRequest` / `CpuRequest` objects without requiring network sockets. |
| **2. Global State & View Router** | `AppState` is singleton source of truth. Navigation uses `MainController.showView(String viewId)`. | **CRITICAL**: Advanced Input Modals MUST NOT open separate JavaFX `Stage` windows. They MUST be injected into `MainController.modalCardContainer` inside `modalOverlay`. |
| **3. UI-Only Ownership Boundary** | Controllers manage UI event bindings only. Parsing/validation logic belongs in `service/input` or `model` components. | Dedicated services (`GraphInputParser`, `CpuInputParser`, `GraphInputValidator`, `CpuInputValidator`) will isolate business logic from FXML controllers. |
| **4. CSS Cascade Atomicity** | `ThemeManager` controls theme stylesheet array replacement (`theme-light.css` / `theme-dark.css`). | Modals must register their stylesheets (`advanced-input.css`) through `ThemeManager`'s atomic stylesheet registration cascade. **Zero inline `style="..."` attributes permitted.** |

---

## 3. Modal Overlay, Focus & Keyboard Integration Boundaries

### 3.1 Shell Modal Architecture (`MainController.java`)
`MainController` defines the primary modal container hierarchy:
```text
StackPane (main-shell)
  ├── BorderPane (topbar, sidebar, workspace-inset, status-bar)
  └── StackPane fx:id="modalOverlay" (styleClass="modal-overlay, modal-backdrop")
        └── StackPane fx:id="modalCardContainer" (alignment="CENTER")
```

### 3.2 Modal Integration Requirements
1. **Container Injection**:
   - Advanced Input Modals (`graph_input_modal.fxml`, `cpu_input_modal.fxml`) must be instantiated via `FXMLLoader` and mounted inside `MainController.modalCardContainer`.
   - Backdrop visibility and managed state are toggled via `modalOverlay.setVisible(true)` and `modalOverlay.setManaged(true)`.
2. **Dimension Specifications**:
   - Primary width: $72\%\text{--}76\%$ of application window (preferred min $940\text{px}$, preferred max $1180\text{px}$).
   - Primary height: $78\%\text{--}82\%$ of application window (preferred min $640\text{px}$, preferred max $820\text{px}$).
   - On small viewports: modal uses $90\%\text{--}92\%$ of available area.
3. **Focus Trap Alignment**:
   - `MainController` attaches a `focusOwnerProperty` listener to prevent focus escaping outside `modalCardContainer` while `modalOverlay.isVisible()`.
   - Input modal controllers must ensure initial control focus is acquired cleanly upon launch.
4. **Dismissal Safeguards**:
   - `modalOverlay` backdrop click and `ESC` key press invoke `MainController.closeModal()`.

---

## 4. Security, Validation & Conversion Hardening

### 4.1 Secure XML Parsing Specification
To eliminate XML External Entity (XXE) vulnerabilities and DTD entity expansion attacks, all XML parsing routines (`DocumentBuilderFactory`) MUST enforce security features:
- Disallow DOCTYPE declarations (`disallow-doctype-decl = true`).
- Disable external general and parameter entities (`external-general-entities = false`, `external-parameter-entities = false`).
- Disable external DTD loading (`load-external-dtd = false`).
- Disable XInclude and entity expansion (`setXIncludeAware(false)`, `setExpandEntityReferences(false)`).

### 4.2 Strict Numeric & Payload Size Rules
- **Numeric Fields**: Edge weights, burst times, arrival times, and priorities must be parsed as strict 32-bit signed integers (`Integer.parseInt`). Floating-point inputs or non-numeric tokens must trigger parse/validation errors without silent truncation.
- **Payload Bounded Size**: Manual and file inputs must enforce a strict file size ceiling (e.g. max 2 MB) to safeguard the FX application thread against memory exhaustion or lockup.

### 4.3 Error Taxonomy Definition

```text
               ┌───────────────────────────────────────────┐
               │              Input Payload                │
               └─────────────────────┬─────────────────────┘
                                     │
                    ┌────────────────┴────────────────┐
                    │     Parseable JSON / Format?    │
                    └────────┬────────────────┬───────┘
                             │ No             │ Yes
                             ▼                ▼
                     ┌───────────────┐┌───────────────┐
                     │ Parse Error   ││ Domain Valid? │
                     └───────────────┘└───────┬───────┘
                                              │
                                     ┌────────┴────────┐
                                     │ No              │ Yes
                                     ▼                 ▼
                             ┌───────────────┐ ┌───────────────┐
                             │ Valid. Error  │ │ Valid / Warn  │
                             └───────────────┘ └───────────────┘
```

1. **Parse Error**: Malformed JSON/XML syntax or invalid CSV layout. Blocks format conversion; `Apply` button disabled.
2. **Validation Error**: Syntax valid, but domain constraints violated:
   - Node count $< 10$ (Graph) or Process count $< 4$ (CPU).
   - **Isolated Vertices (Graph)**: Vertex with zero incident edges. **Must be a validation ERROR blocking Apply & Run.**
   - Missing/blank source or destination vertex (Graph).
   - Negative edge weight, negative arrival time, burst $\le 0$, or Round Robin quantum $\le 0$.
   - Duplicate process names or duplicate vertex IDs.
3. **Warning**: Valid data with non-fatal anomalies (e.g., self-loop edges or duplicate edge definitions). `Apply & Run` enabled with alert badge.

---

## 5. State Synchronization & Controller Wiring

1. **Modal Data Handshake**:
   - Clicking `Mở nhập liệu nâng cao` transfers the active configuration payload to the modal controller.
   - `Áp dụng`: Stores normalized JSON in memory and updates main inspector summary chips.
   - `Áp dụng & Phân tích` / `Áp dụng & Chạy`: Closes modal, updates main inspector summary, and invokes execution (`handleRun()`).
2. **Visual Consistency**:
   - Visual rendering in `GraphCanvas` (noting fixed `A`–`L` node position canvas limitation) and `GanttChartPane` triggers upon receiving a valid response from `AlgorithmClient`.

---

## 6. Recommended Phase Write Scopes & Executable Gate Strategy

To ensure each phase gate is **fully executable and self-contained**:

- **`INPUT-01` — Shared Modal Shell**:
  - Write scope: `shared_input_modal_shell.fxml`, `SharedInputModalController.java`, `advanced-input.css`.
  - Integration: Register `advanced-input.css` in `ThemeManager`'s atomic stylesheet cascade and wire modal invocation to `MainController.modalCardContainer`.

- **`INPUT-02` — Graph Advanced Input Modal**:
  - Write scope: `graph_input_modal.fxml`, `GraphInputModalController.java`, **`GraphInputParser.java`**, and **`GraphInputValidator.java`**.
  - Rationale: Including Graph parser and validator in `INPUT-02` makes the Graph modal gate self-contained and fully executable before moving to CPU.

- **`INPUT-03` — CPU Advanced Input Modal**:
  - Write scope: `cpu_input_modal.fxml`, `CpuInputModalController.java`, **`CpuInputParser.java`**, and **`CpuInputValidator.java`**.
  - Rationale: Including CPU parser and validator in `INPUT-03` makes the CPU modal gate self-contained and fully executable before moving to hardening.

- **`INPUT-04` — Conversion & Validation Hardening**:
  - Write scope: Cross-domain validation hardening, unified error taxonomy display (`Parse Error`, `Validation Error`, `Warning`), and edge case refinement.

- **`INPUT-05` — Responsive, Theme & Accessibility QA**:
  - CSS layout adjustments for target viewports (1366x768, 1440x900, 1920x1080) and Light/Dark ThemeManager integration.

- **`INPUT-06` — Final Integration Review**:
  - Full application verification, Maven clean test suite execution.

---

## 7. Phase Verification Plan
After each phase implementation:
```powershell
.\mvn.cmd clean compile test
```
Verify 0 compilation errors, 0 test failures, and clean UI behavior across Light and Dark themes.
