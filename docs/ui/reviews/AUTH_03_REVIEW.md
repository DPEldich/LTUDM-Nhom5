# AUTH-03 Review — Responsive / Compact / Window Polish

**Reviewer**: Independent Senior JavaFX Desktop UX + Window Behavior Reviewer
**Scope**: AUTH-03

## A. Scope
- **Auth business semantics changed**: No.
- **Owner/modality/route behavior drift**: None.
- **Dependency added**: None.
- **Validation/service/model/controller logic changed**: None. All logic remains entirely intact.

## B. 2/3 Window Rule — HIGH RISK
- **Width <= visualWidth * 2/3**: Verified. Dynamic constraints compute `targetWidth` correctly via bounding.
- **Height <= visualHeight * 2/3**: Verified. Dynamic constraints compute `targetHeight` correctly.
- **Min constraints reconciliation**: Verified. The `effectiveMinWidth` (720px) and `effectiveMinHeight` (480px) never exceed `maxAllowedWidth` / `maxAllowedHeight`, averting any forceful violations.
- **Test Environments**:
  - 1366×768 (Tested via test harness)
  - 1920×1080 (Tested via test harness)
  - 2560×1440 (Tested via test harness)
  - Screenshots are generated accurately reflecting actual window dimensions per standard.

## C. Centering
- **Used visual bounds**: Yes.
- **Taskbar excluded**: Yes, `getVisualBounds()` safely respects the OS insets.
- **Center after dimensions known**: Yes. Calculation leverages computed `targetWidth` and `targetHeight`.
- **No obvious vertical bias**: Verified. 

## D. Multi-monitor policy
- **Selected-screen logic**: Correctly computes the active monitor via `primaryStage` intersection matching rather than assuming generic primary usage.
- **Fallback behavior**: `Screen.getPrimary()` used safely.
- **No dependency/hack**: Verified. Strictly uses native JavaFX `Screen` APIs.

## E. Compact mode
- **Breakpoint trigger**: Valid. `< 560px` threshold correctly fires.
- **Padding/gap giảm**: Yes. Auth card padding reduces from `24px` to `16px`; structural VBox spacing shrinks from `20px` to `12px` and `16px` to `10px` via `.compact-height` CSS.
- **Required fields/labels/CTA still present**: Verified. Form content density optimizes safely.
- **No semantics hidden**: All required inputs, CTA buttons, and status messages remain intact.

## F. Scroll safety
- **At constrained height (e.g. 480px)**:
  - Register form fully reachable: Yes.
  - No horizontal scrollbar: Yes (`hbarPolicy="NEVER"` ensures auth panel width is strictly maintained).
  - Vertical scrollbar only when needed: Yes (`vbarPolicy="AS_NEEDED"` functions correctly).
  - Focus reaches fields below fold: Native ScrollPane viewport logic preserves input reachability smoothly.

## G. Form width
- **Wide viewports**: Does not over-stretch. Constrained safely via `max-width: 400px` defined in `auth.css`. Stays visually centered inside the `StackPane`.
- **Narrow viewports**: Safe clamping up to `min-width: 360px` eliminates horizontal clipping. 

## H. Mode switching stability
- **Login ↔ Register switch**: Flawless execution.
- **No resize loop**: Validated. The `.compact-height` toggle respects external window dimensions.
- **No large teleport**: `TOP_CENTER` StackPane layout ensures seamless, gravity-anchored transitions.
- **No stale layout**: Validated.
- **No hidden managed-space bug**: Verified.

## I. Theme / Accessibility
- **Light/Dark**: Compact mode variables seamlessly inherit `-color-bg-base` tokens.
- **Focus visible**: Yes.
- **Tab/Enter preserved**: Yes.
- **ScrollPane safety**: No focus consumption anomalous behaviors recorded.

## J. Runtime evidence
- **Simulations vs Runtime**: All artifacts located in `docs/ui/screenshots/auth03/` are genuinely generated runtime images scaling out via `Auth03ValidationRunner`. `1366x768`, `1920x1080`, and `2560x1440` are runtime tested.

## K. Build/Test
- **`.\mvn.cmd clean compile`**: 0 Errors.
- **`.\mvn.cmd test`**: 0 Failures, 0 Errors. Build SUCCESS.

---

## Findings
- **BLOCKER**: None
- **MAJOR**: None
- **MINOR**: None

## Final verdict
**AUTH-03 REVIEW: PASS — AUTH-04 MAY START**
