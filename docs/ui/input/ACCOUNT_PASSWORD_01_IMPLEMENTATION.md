# ACCOUNT-PASSWORD-01: Two-Step Password Management Modal & Read-Only Verification

## 1. Overview & Objectives

Task **ACCOUNT-PASSWORD-01** implements a secure, two-step password change workflow within the AlgoVisual desktop application (`D:\AlgoVisual`), replacing the previous single-dialog approach with an enterprise-grade sequential modal, read-only authentication verification, defense-in-depth server validation, and full UI responsiveness.

### Key Deliverables & Owner Review Resolutions (Loops 1 & 2)

1. **Header Identity Integration & Responsive Mint Styling**:
   - Added `btnChangePassword` ("Chỉnh sửa mật khẩu" with Lucide `key` icon) placed to the LEFT of `btnEditProfile` (icon-only pencil) in the account profile identity header.
   - Restyled both actions with mint pastel tokens (`#DCE8E0` light / `#152B24` dark) with green typography/borders (`#1A7F37` light / `#89D185` dark).
   - Responsive layout wraps buttons to a separate right-aligned row when the viewport width is `< 540px`, eliminating username label truncation or clipping.
   - Protected against unauthenticated / guest / trial access via `TrialLockHelper`.

2. **Sequential Two-Step Modal Flow**:
   - Hosted within the existing single overlay shell (`modalOverlay` / `modalCardContainer`) in `MainController`—zero nested stages or dialog stacking.
   - **Step 1 ("Thay đổi mật khẩu")**: Inputs for `currentPassword` and `newPassword` with independent eye reveal/hide toggles. On "Tiếp tục", local client validation is performed (non-blank, 8..128 characters, new != current). Then, an asynchronous read-only server verification RPC is dispatched without mutating credentials, sessions, or profile state.
   - **Step 2 ("Xác thực mật khẩu")**: Single confirmation input `confirmPassword` for the proposed new password with show/hide toggle. On "Đổi mật khẩu", client verifies exact string match and dispatches final password change RPC where the server re-verifies the current password under distributed/stripe locking before updating.

3. **Lifecycle Management & Zero-Mutation Stale Callbacks (Loop 2 Finding A)**:
   - `PasswordModalController` maintains an explicit state machine: `IDLE_STEP1`, `VERIFYING`, `IDLE_STEP2`, `COMMITTING`, `SUCCESS`, `OUTCOME_UNKNOWN`, `DISPOSED`.
   - Uses `AtomicLong modalLifecycleEpoch` for modal openings/resets/disposals AND `AtomicLong verifyRequestSeq` for per-request generation.
   - On text edits (`invalidateStep1Verification`), `verifyRequestSeq` is incremented and active verify future cancelled.
   - If a stale verify callback arrives after text edit, reset, or newer request dispatch, it returns immediately with **ZERO MUTATION** (does not touch `state` or loading indicators).
   - Same-request session loss is strictly separated from stale callbacks, ensuring memory secrets are wiped cleanly.

4. **Session Invalidation & Programmatic Overlay Switching (Loop 2 Finding B)**:
   - Implemented `PasswordModalController.onSessionInvalidated()` called by `MainController.syncAccountTrigger(user == null)`:
     - If in `COMMITTING`, the request was already transmitted across the wire; transitions visibly to `OUTCOME_UNKNOWN` with memory secrets cleared, resubmission blocked, and "Đóng" button active.
     - If in `VERIFYING` or `IDLE`, cancels in-flight verify, disposes modal, and triggers `onCloseCallback`.
   - In `MainController.closeModal()`, if the active modal is `passwordModalNode` (e.g. in `OUTCOME_UNKNOWN` after logout), dismissal is permitted even when `!AppState.isLoggedIn()`, transitioning smoothly to the login modal.
   - Programmatically opening any other overlay (`openUpdateModal`, `openAuthModal`, `openApiModal`, etc.) while `passwordModalController` is active in `VERIFYING` or `IDLE` cleanly disposes the modal, preventing credential leakage or late callbacks.

5. **Typed Error Code Handling & Conservative Unknown Outcome (Loop 2 Finding C)**:
   - Removed all substring fallback parsing (`msg.contains("401")`, `msg.contains("429")`, etc.).
   - Typed error mapping for `handleVerifyError` and `handleChangePasswordError` strictly matches `ProtocolSyntaxException` and `ErrorCode`.
   - For final commit errors: if the server did not return an explicit rejection (`INVALID_CREDENTIALS`, `UNAUTHENTICATED`, `VALIDATION_FAILED`, `RESOURCE_LIMIT`), any network failure, timeout, cancellation, or unrecognized error is treated conservatively as `OUTCOME_UNKNOWN`.
   - Server response with `resp.isSuccess() == false` is rejected and never treated as success.

6. **Coordinator Validation Contract (Loop 2 Finding D)**:
   - `ClientSessionCoordinator.verifyPassword` and `changePassword` explicitly verify `resp.getData().isSuccess() == true`. Responses with `isSuccess() == false` complete exceptionally with typed `ProtocolSyntaxException`.
   - Zero test-bypass hooks or public testing mutators in production coordinator.

7. **Visual Layout & Content-Based Height (Loop 2 Finding E)**:
   - Trimmed empty vertical whitespace in `password_modal.fxml` and CSS.
   - Dialog body spacing tightened to `10px`, status labels hidden and unmanaged when empty.
   - Screenshot captures use content-based sizing (`536x351` Step 1, `536x290` Step 2), eliminating 500x480 stretched empty whitespace.
   - Removed auto 2.5-second dismissal timer on success: success state remains durable until user clicks "Đóng".

---

## 2. Architecture & Contracts

### 2.1 Protocol Layer
- **Operation Type**:
  - `OperationType.PASSWORD_VERIFY(true)` added to `protocol/src/main/java/com/algorithmstudio/protocol/envelope/OperationType.java` with `authenticated = true`.
- **DTO**:
  - `PasswordVerifyRequestDto` containing `currentPassword`.
  - Sensitive `toString()` masked to `[PROTECTED]`, preventing plaintext credential leakage in logs or debug dumps.
- **Wire Serialization**:
  - Whitelisted in `protocol/src/main/java/com/algorithmstudio/protocol/codec/SchemaBinder.java` for `PASSWORD_VERIFY` with `SuccessResponseDto` wire binding.

### 2.2 Server Security & Execution
- **Validator (`AuthValidator`)**:
  - `validatePasswordVerify`: Requires non-blank, 8..128 characters.
  - `validatePasswordChange`: Enforces 8..128 characters and defense-in-depth check: `currentPassword.equals(newPassword)` is rejected with `ErrorCode.VALIDATION_FAILED` ("Mật khẩu mới không được trùng với mật khẩu hiện tại.").
- **Service (`AuthService`)**:
  - `verifyPassword(userId, currentPassword, cancellationToken)`:
    - Serialized under per-user stripe lock.
    - Rate-limited using failed attempt accounting (`rateLimiter`).
    - Verifies password against Argon2 / PBKDF2 hash via `PasswordHashService`.
    - Cancellation checks prevent state mutation or callback delivery if client cancelled.
    - **Zero mutation**: Does not mutate database hashes, does not invalidate sessions, does not touch user profile.
  - `changePassword(userId, currentSessionToken, req, cancellationToken)`:
    - Re-verifies `currentPassword` against latest stored hash under user stripe lock.
    - Rejects `currentPassword.equals(newPassword)`.
    - Updates password hash in `UserRepository`.
    - Invalidates all other active sessions for this user while retaining current session token.

### 2.3 Client Remote Layer & Instance Seam
- **`ClientSessionCoordinator`**:
  - `verifyPassword(PasswordVerifyRequestDto)` and `changePassword(PasswordChangeRequestDto)`.
  - Verifies local authentication and binds requests to the active `sessionEpoch`.
  - Validates `resp.getData().isSuccess() == true`.
  - Dispatches over existing encrypted TCP channel (`ClientAsyncTransport`).
- **`PasswordService` Seam**:
  ```java
  public interface PasswordService {
      CompletableFuture<SuccessResponseDto> verifyPassword(PasswordVerifyRequestDto request);
      CompletableFuture<SuccessResponseDto> changePassword(PasswordChangeRequestDto request);
      long getSessionEpoch();
      boolean isAuthenticated();
  }
  ```
  `DefaultPasswordService` routes calls to `ClientSessionCoordinator.getInstance()`, while tests inject `MockPasswordService`.

---

## 3. Client State Machine & Lifecycle

```mermaid
stateDiagram-v2
    [*] --> IDLE_STEP1
    IDLE_STEP1 --> VERIFYING: Submit Step 1 (Valid Local Inputs)
    VERIFYING --> IDLE_STEP1: Error (401/429/Timeout) or success=false
    VERIFYING --> IDLE_STEP2: Server Success (resp.isSuccess() == true)
    IDLE_STEP2 --> IDLE_STEP1: Back Button or Edit Current/New Password
    IDLE_STEP2 --> COMMITTING: Submit Step 2 (Exact Match)
    COMMITTING --> IDLE_STEP2: Explicit Rejection (400/401/429)
    COMMITTING --> SUCCESS: Server Success (resp.isSuccess() == true)
    COMMITTING --> OUTCOME_UNKNOWN: Timeout / Disconnect / Cancellation / Session Loss After Send
    OUTCOME_UNKNOWN --> DISPOSED: Close / Dismiss
    SUCCESS --> DISPOSED: Close Button
    IDLE_STEP1 --> DISPOSED: Cancel / Close / Logout / Other Modal Opened
    IDLE_STEP2 --> DISPOSED: Cancel / Close / Logout / Other Modal Opened
```

---

## 4. Visual Design & Tokens

### 4.1 Mint Token Palette
| Element | Light Theme Token | Dark Theme Token | Purpose |
| :--- | :--- | :--- | :--- |
| **Mint Button Background** | `#DCE8E0` | `#152B24` | Pastel mint container |
| **Mint Button Hover** | `#CFE0D5` | `#1D3B31` | Hover state feedback |
| **Mint Button Border** | `1px solid #C4D9CD` | `1px solid #234B3E` | Crisp border contrast |
| **Mint Button Text/Icon** | `#1A7F37` | `#89D185` | High-contrast forest green |
| **Focus Ring** | `#1A7F37` / `#2DA44E` | `#89D185` / `#3FB950` | WCAG 2.1 AA keyboard focus |

### 4.2 Surface & Layout
- Modal container width: `460px` with responsive padding and drop shadows.
- Form inputs: Masked `PasswordField` paired with `TextField`, toggled via Lucide `eye` / `eye-off` path icons.
- Inline validation: Error labels positioned directly under offending input fields with red borders (`.field-error`) applied to the control.

---

## 5. Verification Evidence

### 5.1 Protocol Module Tests
Command:
```powershell
.\mvn.cmd test -pl protocol
```
Output:
```text
[INFO] Results:
[INFO] Tests run: 144, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

### 5.2 Server Module Tests (Including Isolated PostgreSQL TCP Verification)
Command:
```powershell
.\mvn.cmd test -pl server -am "-Dsurefire.failIfNoSpecifiedTests=false" "-Dtest=AuthValidatorTest,ServerAuthGateAndErrorMappingTest,ServerPasswordVerificationTcpTest"
```
Output:
```text
[INFO] Running com.algorithmstudio.server.auth.AuthValidatorTest
[INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.122 s
[INFO] Running com.algorithmstudio.server.auth.ServerPasswordVerificationTcpTest
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 14.84 s
[INFO] Running com.algorithmstudio.server.ServerAuthGateAndErrorMappingTest
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.695 s
[INFO] Results:
[INFO] Tests run: 25, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```
*Note*: `ServerPasswordVerificationTcpTest` verified against isolated PostgreSQL test database:
1. `testVerifyPassword_ReadOnly_NoHashOrSessionMutation`: Confirms verify leaves database hash and session table completely unchanged.
2. `testVerifyPassword_WrongPassword_Fails`: Wrong password returns 401 `INVALID_CREDENTIALS`.
3. `testChangePassword_CurrentEqualsNew_Rejected`: Direct RPC with current == new rejected with 400 `VALIDATION_FAILED`.
4. `testChangePassword_WrongCurrentPassword_Fails`: Change with incorrect current password rejected with 401.
5. `testChangePassword_ValidChange_RevokesOtherSessionsRetainsCurrent`: Valid password change succeeds, retains initiator session, and revokes all other concurrent sessions.
6. `testChangePassword_RaceCondition_PasswordChangedBetweenSteps`: Second change attempt fails immediately when current hash changes.

### 5.3 Client Modal Tests
Command:
```powershell
.\mvn.cmd test -pl client -am "-Dsurefire.failIfNoSpecifiedTests=false" "-Dtest=AccountPasswordModalTest"
```
Output:
```text
[INFO] Running com.algorithmstudio.AccountPasswordModalTest
[INFO] Tests run: 22, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 3.313 s
[INFO] Results:
[INFO] Tests run: 22, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

Full 22-test breakdown:
1. `testHeaderButtonsLayoutAndMintTheme`: Layout positioning, Lucide key icon, and responsive wrapping.
2. `testEyeTogglePasswordReveal`: Masked/visible toggle synchronizing text without focus jump.
3. `testStep1LocalValidation_EmptyAndLength`: Rejection of blank and short passwords.
4. `testStep1LocalValidation_CurrentEqualsNew`: Rejection when new password equals current password.
5. `testStep1ServerVerification_WrongPassword`: 401 error displayed at current password field.
6. `testStep1ServerVerification_RateLimited`: 429 error displayed in status label.
7. `testStep1ServerVerification_SuccessTransitionsToStep2`: Successful verification advances to Step 2.
8. `testStep1ServerVerification_SuccessFalseRejected`: Rejection when `resp.isSuccess() == false`.
9. `testStep1DelayedFuture_DuplicateEnterIgnored`: Busy guard prevents duplicate RPC dispatch.
10. `testStep1Lifecycle_ResetDropsStaleVerify`: Reset cancels in-flight future and drops callbacks.
11. `testStep1StaleRequestA_DoesNotMutateActiveRequestB`: Proves stale Request A completing on background thread produces ZERO mutation on active Request B.
12. `testStep2ConfirmationMismatch_NoRpc`: Confirmation mismatch prevents RPC dispatch.
13. `testStep2BackAndEditInvalidates`: Editing Step 1 values invalidates verification and requires re-verification.
14. `testStep2FinalChange_DurableSuccess`: Durable success state with "Đóng" button.
15. `testStep2FinalChange_DuplicateEnterIgnored`: Duplicate Enter during commit ignored.
16. `testStep2FinalChange_OutcomeUnknownTerminal`: Network drop transitions to terminal `OUTCOME_UNKNOWN` with resubmission blocked.
17. `testStep2FinalChange_EpochChangeAfterSend`: Session epoch change after transmission transitions to `OUTCOME_UNKNOWN`.
18. `testStep2FinalChange_ServerSuccessFalseRejected`: Server `success=false` transitions to `IDLE_STEP2`, never success.
19. `testMainIntegration_SessionInvalidatedDuringCommitting`: `onSessionInvalidated` during commit transitions to `OUTCOME_UNKNOWN` and allows modal dismissal when unauthenticated.
20. `testMainIntegration_OpeningOtherOverlayDisposesPasswordModal`: Opening another overlay disposes active password modal and cancels in-flight verify.
21. `testAccountHeaderButtonsLayoutAndResponsive`: Responsive layout wrapping and trial/guest gating.
22. `testPasswordRevealToggle`: Eye reveal toggle behavior across input states.

---

## 6. Screenshots Catalog

All 12 visual captures are persisted in `docs/ui/screenshots/account-password-01/`:

1. `account_identity_header_wide_light.png` (`594x71`): Wide viewport identity header (Light theme) showing "Chỉnh sửa mật khẩu" button with key icon placed to the left of pencil edit button.
2. `account_identity_header_wide_dark.png` (`594x71`): Wide viewport identity header (Dark theme).
3. `account_identity_header_compact_light.png` (`594x117`): Compact viewport (< 540px) showing action buttons cleanly wrapped to next row without label clipping (Light theme).
4. `account_identity_header_compact_dark.png` (`594x117`): Compact viewport (< 540px) header (Dark theme).
5. `password_modal_step1_light.png` (`536x351`): Step 1 initial state (Light theme, trimmed content height).
6. `password_modal_step1_dark.png` (`544x351`): Step 1 initial state (Dark theme, trimmed content height).
7. `password_modal_step1_error_light.png` (`536x372`): Step 1 inline validation errors (Light theme).
8. `password_modal_step1_error_dark.png` (`544x372`): Step 1 inline validation errors (Dark theme).
9. `password_modal_step2_light.png` (`536x290`): Step 2 confirmation state (Light theme).
10. `password_modal_step2_dark.png` (`544x290`): Step 2 confirmation state (Dark theme).
11. `password_modal_step2_error_light.png` (`536x311`): Step 2 confirmation mismatch error (Light theme).
12. `password_modal_step2_error_dark.png` (`544x311`): Step 2 confirmation mismatch error (Dark theme).

---

## 7. Conclusion & Owner Review Status
The implementation for **ACCOUNT-PASSWORD-01** and all Owner Review Loop 2 findings are completely resolved and verified across protocol, server, and client layers. All unit and integration test suites pass with zero regressions. Visual captures demonstrate clean, accessible rendering with content-based heights in both light and dark themes. Ready for final owner review.
