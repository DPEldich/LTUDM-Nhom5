# UI-11 CHANGELOG — Accessibility & Keyboard Navigation Hardening

## 1. Overview
- **Task**: UI-11 — Accessibility & Keyboard Navigation Hardening
- **Role**: Senior JavaFX Accessibility Engineer + Desktop UX Architect
- **Goal**: Harden entire desktop application for keyboard navigation, focus semantics, focus visibility, accessibleText, Tooltip coverage, non-color-only communication, contrast sanity, and reduced-motion behavior without modifying business/algorithm logic or introducing external dependencies.

---

## 2. Files Modified & Created

### Created
1. `docs/ui/UI_11_ACCESSIBILITY_MATRIX.md`
   - Detailed screen-by-screen accessibility matrix covering Keyboard path, Focus order, Icon-only controls, Error/state communication, Non-color cues, Issues fixed, and Remaining limitations.
2. `src/test/java/com/algorithmstudio/Ui11AccessibilityValidationRunner.java`
   - Automated JavaFX test runner verifying keyboard focus ring visibility, modal initial focus, modal focus trap redirection, and dark mode contrast.
3. `docs/ui/screenshots/ui11/`
   - `01_focus_shell.png` — Shell navigation focus ring in Light mode.
   - `02_focus_graph.png` — Graph inspector action button focus ring.
   - `03_focus_cpu.png` — CPU algorithm switcher button focus ring.
   - `04_focus_modal.png` — Update Profile dialog with initial focus on `#txtUsername` and active focus trap.
   - `05_dark_focus.png` — High-contrast focus rings in Dark mode on segmented controls and sidebar navigation.
4. `docs/ui/UI_11_CHANGELOG.md`
   - This document.

### Modified
1. `src/main/resources/com/algorithmstudio/css/layout.css`
   - Added `.nav-button:focused` focus indicator rule (`-fx-border-color: -color-focus; -fx-border-width: 2px; -fx-border-radius: 7px;`).
   - Hardened `.rail-btn-active` border token to `-color-accent-fill` with 1.5px border, eliminating CSS conversion warnings.
2. `src/main/java/com/algorithmstudio/controller/MainController.java`
   - Added global `Escape` key event filter to dismiss active modals when authenticated (`closeModal()`).
   - Implemented native JavaFX modal focus trap via `newScene.focusOwnerProperty()` listener to redirect stray focus back into `modalCardContainer`.
   - Implemented programmatic initial focus assignment (`openUpdateModal()` focuses `#txtUsername`, `openApiModal()` focuses `#btnCloseModal`, `openAuthModal()` focuses `#loginUsername`).
3. `src/main/java/com/algorithmstudio/controller/ApiModalController.java`
   - Added Escape key close hint to close button tooltip: "Đóng cửa sổ (Escape)".
   - Set `accessibleText="Đóng cửa sổ"` on `btnCloseModal`.
4. `src/main/java/com/algorithmstudio/controller/UpdateModalController.java`
   - Added Enter key handlers on `#txtUsername`, `#txtPassword`, `#txtFullName` to trigger `handleSave()`.
5. `src/main/resources/com/algorithmstudio/view/api_modal.fxml`
   - Added `<Tooltip text="Đóng cửa sổ (Escape)" />` and `accessibleText="Đóng cửa sổ"` to `btnCloseModal`.
6. `src/main/resources/com/algorithmstudio/view/update_modal.fxml`
   - Added `accessibleText` attributes to all form controls (`#txtUsername`, `#txtPassword`, `#txtFullName`, `#cmbGender`, `#dpDob`).
7. `src/main/resources/com/algorithmstudio/view/auth_modal.fxml`
   - Added `accessibleText` attributes across both Login and Register panel controls and submit buttons.
8. `src/main/resources/com/algorithmstudio/view/login.fxml`
   - Added `accessibleText` attributes across standalone Login and Register tab buttons, form fields, and submit buttons.
9. `src/main/resources/com/algorithmstudio/view/landing.fxml`
   - Added `accessibleText` attributes to Quick Action cards (`btnQuickGraph`, `btnQuickCpu`, `btnOpenDatasets`).
10. `src/main/resources/com/algorithmstudio/view/overview.fxml`
    - Added `accessibleText` attributes to workspace navigation buttons (`btnOpenGraph`, `btnOpenCpu`).
11. `src/main/resources/com/algorithmstudio/view/graph.fxml`
    - Added `accessibleText` attributes to file chooser, source node, destination node, algorithm selector, execution mode selector, JSON textarea, run button, reset button, and export button.
12. `src/main/resources/com/algorithmstudio/view/cpu.fxml`
    - Added `accessibleText` attributes to algorithm segmented buttons (FCFS, SJF, Priority, RR), quantum input, priority mode dropdown, JSON editor, run button, reset button, and export button.
13. `src/main/resources/com/algorithmstudio/view/datasets.fxml`
    - Added `accessibleText` attributes to filter segmented buttons (All, Graph, CPU), search input, add dataset buttons, and row action triggers.
14. `docs/ui/UI_DESIGN_SYSTEM.md`
    - Added Section 23: Accessibility & Keyboard Navigation System.

---

## 3. Keyboard Navigation Hardening Summary
- **No Keyboard Traps**: Every screen can be entered and exited via keyboard (`Tab`, `Shift+Tab`, `Space`, `Enter`, `Escape`).
- **Focus Order**: Logically aligned with visual layout across all panels.
- **Focus Rings**: Universal 2px `-color-focus` outline in Light (`#005FB8`) and Dark (`#007FD4`) modes with 0 layout shift.
- **Icon-Only Buttons**: 100% covered by descriptive `accessibleText` and hover `Tooltip`.
- **Non-Color States**: Active routes, selected algorithms, validation errors, and server connection status all utilize supplementary text, bold font weights, and border indicators.
- **Reduced Motion**: Confirmed zero decorative transitions or animation loops exist in the application.
