# INPUT-CONSOLE-01: Graph Console Input Implementation Report (Owner Review Loop 2)

## 1. Overview & Objective
Task **INPUT-CONSOLE-01** introduces a dedicated third input mode, **"Nhập tay Console"**, alongside the existing "Nhập tay" (Freeform text) and "Từ file" (File import) modes in the Graph Input Workspace Modal (`GraphInputModalController`).

The Console format provides a competitive-programming style raw numeric graph specification (`n m` followed by `m` lines of `u v w`) with:
- Direct 1-based numeric vertex labels (`1..n`) on the canvas without synthetic `A`, `B`, `...` remapping.
- Strict token-level validation and bounding for edge weights, loops, duplicate edges, and arity.
- Sidebar-driven Source and Destination endpoint specification (`1..n`).
- A rich editor feel featuring line-number gutter markers, scroll-aware token underlines and background highlights, an edge counter, and a collapsible bounded diagnostics list.
- One-way normalization into existing canonical schemas (`JSON`, `Plaintext`, `XML`).
- Strict lifecycle isolation guaranteeing zero regression on existing CPU scheduling input, file routes, or freeform graph editing.

---

## 2. Specification & Contracts

### 2.1 Grammar & Structure
- **Header Line**: The first non-blank, non-comment line must contain exactly two integers: `n` (number of vertices) and `m` (number of declared edges).
- **Data Lines**: Exactly `m` non-blank, non-comment lines must follow, each containing exactly three values: `u v w` (source endpoint, destination endpoint, weight).
- **Comments & Whitespace**:
  - Full-line comments starting with `#` are supported anywhere and ignored by the parser.
  - Leading, trailing, and inter-token whitespace / tabs are accepted.
  - Blank lines are skipped without impacting 1-based line number reporting.
- **Node IDs**: ASCII digits `1..n` are retained as numeric strings and rendered directly as canvas labels.
- **Source & Destination**:
  - Exclusively configured via sidebar fields; never present in the Console body text.
  - Validated as positive decimal integers in the range `[1, n]`.
  - Leading zeros (e.g. `001`) are canonicalized to decimal integers (`1`).
  - Equal source and destination (`source == destination`) is explicitly allowed.

### 2.2 Validation Matrix
| Rule | Condition | Severity / Behavior |
| :--- | :--- | :--- |
| **Header Arity** | Tokens $\ne 2$ on header line | `PARSE_ERROR`, points to header line span |
| **Vertex Count $n$** | $n \le 0$ or non-integer | `PARSE_ERROR` / `ERROR`, points to $n$ token |
| **Defensive Cap $n$** | $n > 10,000$ | `ERROR`, defensive size cap prevents OOM |
| **Edge Count $m$** | $m < 0$ or non-integer | `PARSE_ERROR` / `ERROR`, points to $m$ token |
| **Defensive Cap $m$** | $m > 50,000$ | `ERROR`, defensive size cap prevents OOM |
| **Impossible Edges** | $m > n(n-1)/2$ (Undirected) or $m > n(n-1)$ (Directed) | `ERROR`, points to $m$ token, overflow-safe computation |
| **Data Line Arity** | Tokens $\ne 3$ on edge line | `ERROR`, points to line character span |
| **Endpoints $u, v$** | Non-digits or out of range $1..n$ | `ERROR`, pinpoint token span ($u$ or $v$) |
| **Self Loops** | $u = v$ | `ERROR`, points to $u \dots v$ span |
| **Duplicate Edges (Undirected)** | $(u, v)$ or $(v, u)$ seen earlier | `ERROR`, points to current line and cross-references original line number |
| **Duplicate Edges (Directed)** | $(u, v)$ identical to previous $(u, v)$ | `ERROR` (reversed $(v, u)$ is permitted as distinct directed edge) |
| **Weights $w$** | Decimal positive integers $1 \le w \le 2,147,483,647$ | Rejects negatives, zero, floats (`2.0`), scientific (`1e3`), or $> 2^{31}-1$ |
| **Missing Edges** | Entered rows $< m$ | `ERROR`, points specifically to header $m$ token; suppressed during live typing on incomplete rows |
| **Excess Edges** | Entered rows $> m$ | `ERROR`, points to redundant data line |
| **Sidebar Endpoints** | Source / Dest empty, non-digit, or $< 1$ or $> n$ | `SIDEBAR_ERROR`, inline error label under field with red error border |

---

## 3. Architecture & Owner Review Loop 2 Refactoring

### 3.1 Editor Geometry & Range Shapes
- **Public Range Shapes**: Eliminated all hardcoded line-height / character-width metric estimations. In `ConsoleEditorPane`, token highlights query `Text.rangeShape(start, end)` directly from the internal `Text` node inside `.content`, with fallback to `TextAreaSkin.getCharacterBounds(int)`. Coordinates are mapped `localToScene` $\rightarrow$ `sceneToLocal` with highlights clipped strictly to the text content viewport.
- **Scroll & Font Aware**: Highlights dynamically respond to `scrollTop`, `scrollLeft`, tab indentation (`\t`), newlines, and font changes.
- **Fixed-Width Theme-Aware Gutter**: `gutterCanvas` has a fixed width of `48.0px` (`minWidth = prefWidth = maxWidth = 48.0px`), preventing horizontal squishing by `HBox` layout. Row numbers align right near the separator (`width - 8.0`), while severity markers (red/yellow/blue dots) sit on the left at `x = 12.0`. Theme-aware colors apply automatically (Light: `#f6f8fa` bg, `#d0d7de` border, `#57606a` text; Dark: `#1e2029` bg, `#3f4455` border, `#8b949e` text).

### 3.2 Responsive Status Bar & 3-Row Bounded Error List
- **Responsive Status Bar**: Replaced `HBox` with `BorderPane` (left: compact edge and issue counters; right: `btnToggleErrorList` with `minWidth = USE_PREF_SIZE`), ensuring the toggle button is always fully visible and never pushed off-screen.
- **Bounded Error List**: Configured `lstErrors` with `minHeight = 96.0px`, `prefHeight = 105.0px`, `maxHeight = 120.0px`, displaying exactly 3 concise rows at 940x640. Messages wrap smoothly (`lblContent.setWrapText(true)` with maxWidth binding) and tooltips provide full details.
- **Vertical Hierarchy & Editor Shrinking**: Applied `minSize = 0` and `prefHeight = 0` with `Priority.ALWAYS` on `editorBox` and `Priority.NEVER` on `statusBar` and `errorListContainer`. At 940x640, `editorBox` shrinks cleanly to ~194px, preventing vertical collision or overlap with the bottom hint bar.

### 3.3 Delayed Normalize & Asynchronous Generation Guards
- In `InputWorkspaceController`, added `selectNormalizedOnValidationSuccess` generation guard.
- When `#inputNormalize` is fired for Console, it sets `selectNormalizedOnValidationSuccess = true` and triggers `validate(true)`.
- If validation succeeds, it transitions to Tab 1 (Normalize) after async completion under the matching generation guard. On failure, it remains on Tab 0 (Source Editor) and reveals the first error.
- Non-Console modes (Freeform Graph and CPU) maintain their original immediate Tab 1 selection.

### 3.4 Server Diagnostics Caching Across Debounce
- In `GraphInputModalController`, authoritative server diagnostics (`cachedServerDiagnostics`, `cachedServerRaw`, `cachedServerContext`) are cached upon explicit validation.
- When caret movement triggers debounced local checks (>400ms), if the raw text and sidebar context remain unchanged, authoritative server errors (e.g. minimum 10 vertices, isolated vertices) are merged into the editor diagnostics list.
- Any textual edit or mode switch invalidates the cache immediately.
- Shell status badge updates immediately on local keystrokes ("Có lỗi", "Đang nhập...", "Chưa kiểm tra").

### 3.5 File Selection & Oversize Conversion Recovery
- **File Load Hooks**: Added `beforeFileLoaded` and `afterFileLoaded` lifecycle hooks in `InputWorkspaceController`. When loading a file while in Console mode, the Console snapshot is preserved before switching to "Từ file", and imported file content is placed into the editor and stored in the "Từ file" snapshot.
- **Oversize Conversion Recovery**: When normalized conversion exceeds 2 MB, `cmbNormalizedTargetFormat` remains enabled; only Copy and Save buttons are disabled, status shows "Có lỗi", and an error diagnostic is displayed. Selecting "JSON (Canonical)" recovers cleanly.

---

## 4. Verification Evidence & Test Execution

### 4.1 Maven Test Suite Execution
All active modules compile cleanly and pass their test suites:

| Module | Command | Tests Run | Failures | Errors | Result |
| :--- | :--- | :---: | :---: | :---: | :---: |
| **`protocol`** | `.\mvn.cmd test -pl protocol` | 127 | 0 | 0 | **BUILD SUCCESS** |
| **`algorithm-core`** | `.\mvn.cmd test -pl algorithm-core` | 19 | 0 | 0 | **BUILD SUCCESS** |
| **`client` (focused)** | `.\mvn.cmd test -pl client -Dtest="ConsoleInputInteractionTest,ConsoleVisualCaptureTest"` | 18 | 0 | 0 | **BUILD SUCCESS** |

### 4.2 Dedicated Test Suites
1. **`ConsoleInputInteractionTest`** (17 tests in `client`):
   - `testInputModesAndFormatSelectorVisibility`: Mode switching hides/restores format selector and activates/deactivates `ConsoleEditorPane`.
   - `testSidebarInlineErrors`: Inline error label and red border on out-of-range source/destination.
   - `testIncompleteCaretLineInConsoleEditor`: Debounced local check handles incomplete caret line (`"10 2\n1 2 5\n2 3"`) gracefully with `INCOMPLETE` severity and status "Đang nhập..." without moving caret.
   - `testNormalizeOneWayConversion`: One-way conversion disabled until valid, generates JSON/Plaintext/XML without modifying Console draft.
   - `testCpuModalRegressionSafety`: CPU scheduling modal retains strictly 2 input modes and visible format selector.
   - `testModalDisposal`: Stops debouncer, deactivates console editor, and unbinds listeners.
   - `testModeRoundtripPreservesNonconsolePlaintextAndEmptyDraft`: Separate snapshot tracking preserves Plaintext/JSON drafts, sources, and empty console drafts.
   - `testTextAreaReparentingCorrectness`: `txtRawEditor` is safely restored to `editorWrapper` on disposal.
   - `testTokenDiagnosticsOffsets`: Pinpoints exact character offsets for underlines.
   - `testNoServerCallsOnTyping`: Debounced typing checks never invoke remote server.
   - `testExplicitValidationFailureBehavior`: Stays on Tab 0 (Source Editor) on failure and reveals first error.
   - `testSidebarDiagnosticNavigation`: Clicking sidebar diagnostic triggers focus navigation to sidebar field.
   - `testExplicitButtonsWithDelayedValidator`: Verifies `#inputNormalize` stays on Tab 0 during async validation, switches to Tab 1 on success, stays on Tab 0 on failure, and preserves CPU modal behavior.
   - `testServerDiagnosticsCachedAcrossCaretMovement`: Authoritative server errors (e.g. min 10 vertices) remain in error list on debounced caret movement (>400ms) and are invalidated on text edits.
   - `testFileSelectionWhileInConsolePreservesConsoleDraft`: Loading file while in Console mode preserves Console draft and source/dest across roundtrip.
   - `testOversizeXmlConversionRecovery`: Disables Copy/Save on conversion error while keeping format selector enabled, recovering cleanly on JSON selection.
   - `testRenderedGeometryUnderRealSceneAndCss`: Verifies under real Scene and CSS that `Text.rangeShape` token bounds coincide with highlight canvas bounds after vertical/horizontal scroll and tab prefixes in both themes.

2. **`GraphConsoleParserTest`** (16 tests in `protocol`):
   - All 16 tests covering header arity, bounds ($n \le 10,000, m \le 50,000$), duplicate edges, self-loops, positive weights ($1 \le w \le 2^{31}-1$), token offsets, incomplete caret line, and one-way serializers.

### 4.3 High-Fidelity Rendered Screenshots
Captured via `ConsoleVisualCaptureTest` into `target/input-console-01/screenshots/`:
- `console_light_1366x900.png`: Standard viewport (1366x900) in Light theme.
- `console_dark_1366x900.png`: Standard viewport (1366x900) in Dark theme.
- `console_light_940x640.png`: Small modal layout (940x640) in Light theme.
- `console_dark_940x640.png`: Small modal layout (940x640) in Dark theme.
- `console_with_diagnostics_light_940x640.png`: Light theme with stable 48px gutter, pinpoint underlines on `5`, `99`, `abc`, status bar with visible toggle button, exactly 3 rows of errors in bounded list, and zero vertical overlap.
- `console_with_diagnostics_dark_940x640.png`: Dark theme counterpart with matching theme colors and geometry.
- `console_normalized_preview_light.png`: Canonical preview in Light theme.
- `console_normalized_preview_dark.png`: Canonical preview in Dark theme.

---

## 5. Scope & Regression Safety
- **No changes to CPU Scheduling Modal**: Verified through `testCpuModalRegressionSafety` (strictly 2 input modes, format selector visible, unaffected by Console components).
- **No changes to Freeform or File Modes**: Freeform and file import maintain their exact semantics, formats, and sample data.
- **No changes to Global State**: Pre-existing unstaged modifications in `RunApplication.md` and `docs/trial/screenshots/` were strictly preserved untouched. Global TODO/CHANGELOG files remain unmodified.
- **Resource Cleanup**: `ConsoleEditorPane` canvas bindings and debouncers are cancelled upon disposal, and `txtRawEditor` is reparented to its original FXML container.
