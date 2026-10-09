> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 05: Auth & Session Contract

## 1. Authentication Mechanism
The application uses **Local Simulated Authentication**.
- **Source of Truth**: `LoginController.java` & `AuthModalController.java`.
- **Storage**: In-memory `AppState.users` List. No database, no local file persistence for accounts.
- **Default Account**: Username: `demo`, Password: `demo123`.

## 2. Supported Capabilities
- **Login**: Validates against the `AppState.users` list. On success, transitions via `App.showMainView()` (initial load) or sets state and closes modal (in-app).
- **Register**: Validates required fields, checks for duplicate username, adds to in-memory list, and switches back to Login tab with success message.
- **Fields (Login)**: Username, Password.
- **Fields (Register)**: Username, Password, Full Name, Gender (ComboBox), Date of Birth (DatePicker).

## 3. Keyboard / Accessibility
- `Enter` key gracefully advances focus to the next field.
- Pressing `Enter` on the last field submits the form.
- The `auth_modal.fxml` implements a focus trap so users cannot tab into the background application while unauthenticated.

## 4. Unsupported Capabilities (Do NOT hallucinate these)
The following features **do not exist** and should not be referenced as existing functionality:
- Backend / API Authentication (No JWT, no network calls).
- "Remember Me" or Session Persistence (State resets entirely upon app restart).
- Forgot Password / Password Reveal (Eye icon).
- Async loading states during login (Login is instantaneous).
