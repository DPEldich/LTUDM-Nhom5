# UI-04 Changelog — Login & Authentication Redesign

## 1. Overview
TASK UI-04 redesigns the standalone Login/Register experience and the in-app Auth Modal according to Apple-inspired desktop principles (*Clarity · Deference · Depth · Consistency · Softness · Reuse first*). All existing authentication logic, AppState semantics, and user storage models are strictly preserved.

---

## 2. Files Changed & Created

### 2.1 New Files
- `src/main/resources/com/algorithmstudio/css/screens/auth.css`:
  - Implements screen-specific layout and surface tokens for `.auth-root`, `.auth-panel`, `.auth-brand`, `.auth-segmented-box`, `.auth-segment-btn`, `.auth-modal`, `.auth-error-msg`, and `.auth-hint-box`.
  - Zero hardcoded colors or hex values; strictly references design tokens from `theme.css`.

### 2.2 Modified Files
- `src/main/resources/com/algorithmstudio/view/login.fxml`:
  - Complete redesign into a centered 440px `.auth-panel` card with Soft Profile 16px corner radius.
  - Replaced bulky tabs with a sleek `.auth-segmented-box`.
  - Aligned fields with UI-02 specifications: 32px height, 8px radius, bold 12px labels above inputs.
  - Reorganized Register form into a 2-column layout for Username/Password and Gender/DOB, eliminating layout jump when toggling modes.
  - Replaced noisy demo hint card with an unobtrusive inline `.auth-hint-box`.
  - Eliminated 100% of inline style attributes (`style=""`).
- `src/main/resources/com/algorithmstudio/view/auth_modal.fxml`:
  - Synchronized dialog layout with `login.fxml` visual language.
  - Root styled as `.auth-modal` with 16px radius, fitted height (`maxHeight="-Infinity"`), eliminating vertical empty void.
  - Added `<Tooltip>` and `accessibleText` to `btnCloseModal`.
  - Eliminated 100% of inline style attributes.
- `src/main/java/com/algorithmstudio/controller/LoginController.java`:
  - Replaced inline style mutations in `setMessage` with semantic CSS classes (`.auth-error-msg` / `.auth-success-msg`).
  - Added automatic focus to first field on mode switch (`loginUsername` / `regUsername`).
  - Added Enter key handling on `regFullName` to submit registration.
  - Added safe null-checks for all header and note decorations.
- `src/main/java/com/algorithmstudio/controller/AuthModalController.java`:
  - Replaced inline style mutations with semantic classes (`.auth-error-msg` / `.auth-success-msg`).
  - Added automatic focus to first field on mode switch.
  - Added Enter key handling on `regFullName` to submit registration.
  - Added safe null-checks and accessibility bindings.
- `src/main/java/com/algorithmstudio/App.java`:
  - Adjusted standalone login window dimensions to 450 × 620px (min: 420 × 560px), achieving optimal desktop proportions and zero scrollbars.
- `src/main/java/com/algorithmstudio/util/ThemeManager.java`:
  - Registered `auth.css` in the stylesheet pipeline (Layer 5) ensuring immediate styling and seamless light/dark toggling across all scenes.
- `docs/ui/UI_DESIGN_SYSTEM.md`:
  - Added Section 16 ("Authentication & Login Desktop System").

---

## 3. Structural Comparison: Legacy vs UI-04 Redesign

| Feature | Legacy Auth Experience | UI-04 Redesigned Desktop Auth |
|:---|:---|:---|
| **Form Surface** | Heavy 500px card nested inside background with redundant headers. | Floating 440px `.auth-panel` with Soft Profile 16px radius, `-color-bg-base`, 1px subtle separator. |
| **Window Dimensions** | 560 × 720px (excessive vertical blank space). | 450 × 620px (optically balanced, centered, zero vertical void). |
| **Mode Switching** | Full-width buttons using primary button styling simultaneously. | Sleek `.auth-segmented-box` with `.auth-segment-btn-active`, single primary action. |
| **Field Metrics** | Generic unpadded inputs with inconsistent font sizes. | Standardized 32px height, 8px radius, muted prompt text, 12px bold labels above inputs. |
| **Register Layout** | 6 stacked rows causing large height jumps upon tab change. | 2-column compact layout (Username/Password side-by-side), minimal height delta (<45px). |
| **Validation Messages** | Inline style mutations (`-fx-text-fill: red`). | Semantic classes (`.auth-error-msg`, `.auth-success-msg`) adhering to token architecture. |
| **Keyboard Flow** | Enter supported only on Login password. | Enter key seamlessly submits both Login and Register; Tab order is strictly linear. |
| **Accessibility** | Missing tooltips on modal close button. | Full tooltips and `accessibleText` on icon controls; WCAG dual-signal error states. |

---

## 4. Verification & Validation Evidence
All 5 required screenshot artifacts have been generated in `docs/ui/screenshots/ui04/`:
1. `01_login_light.png`: Light mode standalone login window at 450×620px.
2. `02_login_dark.png`: Dark mode standalone login window at 450×620px.
3. `03_register.png`: Compact Register form mode with side-by-side username/password fields.
4. `04_login_validation.png`: Inline error message displayed when submitting empty credentials.
5. `05_auth_modal.png`: In-shell Auth Modal dialog with fitted height, centered over the Main Shell.
