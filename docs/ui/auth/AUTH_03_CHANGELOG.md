# AUTH-03 Changelog

## 1. Responsive Window Sizing (App.java)
- **2/3 Window Rule**: Added calculation in `showLoginView()` to limit max width/height to 2/3 of visual bounds (max 1040x680).
- **Min constraints reconciliation**: Enforced effective min width/height safely to ensure it never violates the 2/3 bounds (e.g. min 720x480 vs maxAllowedWidth).
- **True Centering**: Replaced `centerOnScreen()` with bounds-based math (`x = visualMinX + (visualWidth - targetWidth)/2`).
- **Multi-Monitor**: `showLoginView()` now calculates selected screen based on current window location or primary screen.
- **Centralized Constants**: Added `AUTH_TARGET_WIDTH_MAX`, `AUTH_TARGET_HEIGHT_MAX`, `AUTH_MIN_WIDTH_MAX`, `AUTH_MIN_HEIGHT_MAX`, `AUTH_COMPACT_HEIGHT_THRESHOLD` to `App.java`.

## 2. Compact-Height Mode
- **Trigger**: Implemented `scene.heightProperty()` listener in `App.java` that triggers `< 560px` threshold.
- **Root Class Injection**: Injects `.compact-height` styleClass to the scene's root node dynamically.
- **auth.css update**: Added `.compact-height` CSS selectors to shrink padding (from 24px to 16px) and interior vertical spacing (from 20px/16px to 12px/10px).

## 3. Structural Refactoring for Responsiveness
- **Removed Hardcoded Spacing**: Replaced all inline `spacing="20"`, `spacing="16"`, `spacing="4"`, `spacing="12"` in `login.fxml` and `auth_modal.fxml` with CSS classes.
- **Added semantic layout classes**: `.auth-panel-content`, `.auth-header-box`, `.auth-fields-box`, `.auth-field-group`, `.auth-action-box`, `.auth-gender-dob-box` for layout control in `auth.css`.
- **ScrollPane safety**: Preserved existing ScrollPane behavior. Form content shrinks to 360px safely. No horizontal scroll is created due to `hbarPolicy="NEVER"`.

## 4. Automation & Testing
- Developed `Auth03ValidationRunner` to automate screenshot generation for all edge cases including 1366x768, 1920x1080, 2560x1440, and compact 720x480.
- Preserved existing Light/Dark compatibility and Accessibility flow. No controller logic drifted.
