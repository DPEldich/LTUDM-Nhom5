> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 08: Dataset & Account Contracts

## 1. Dataset Contract (`DatasetsController`)
- **Responsibility**: Provides quick access to sample Graph payloads and CPU process lists to populate the workspaces.
- **Data Source**: Currently hardcoded/static local lists in the controller (`loadDatasets()`).
- **Capabilities**:
  - Filter by category (Graph vs CPU).
  - Search by title.
  - "Use Dataset" action (`Sử dụng`) navigates the user to the corresponding workspace (Graph or CPU) and should theoretically pre-fill the input area (currently placeholder behavior).
- **Limitations**: There is no persistence mechanism for user-created datasets, nor is there a remote database to share datasets.

## 2. Account Contract (`AccountController` & `UpdateModalController`)
- **Responsibility**: Displays current user profile and allows editing.
- **Fields Managed**: Full Name, Gender, Date of Birth, Password. (Username is typically immutable after creation).
- **Update Flow**:
  1. User clicks Edit (`btnEditProfile`).
  2. `MainController.openUpdateModal()` displays `update_modal.fxml`.
  3. `UpdateModalController` saves changes to the `AppState.currentUser` reference.
  4. Global `AppState` listeners trigger `AccountController.syncUserData()` to instantly reflect changes on the UI.
- **Logout Flow**:
  - `App.logout()` clears `currentUser` and switches the Scene root back to the Login view.
- **Limitations**: No backend security, no local persistence. Profile changes are lost when the app closes.
