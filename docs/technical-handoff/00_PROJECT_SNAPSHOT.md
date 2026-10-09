> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 00: Project Snapshot

## Project Identity
AlgoVisual (Algorithm Studio) is a JavaFX 17 desktop application designed for visual analytics of algorithms. It primarily focuses on Graph algorithms (Shortest Path) and CPU Scheduling visualization (FCFS, SJF, Priority, Round Robin) using custom interactive visualizations.

## Architecture Summary
The application follows a monolithic MVC pattern:
- **UI**: Pure JavaFX (FXML + CSS), strictly styled without inline CSS or hardcoded layout coordinates.
- **State**: Singleton `AppState` using the Observer pattern (Listeners) for User session, Theme, and Navigation state.
- **Controllers**: Granular controllers per screen (`OverviewController`, `GraphController`, etc.), managed by a root `MainController` for the primary workspace shell.
- **Data**: In-memory models and local file-based loading (no external database or backend API).

## Build Health
- **Verified Command**: `.\mvn.cmd clean compile test`
- **Result**: PASS (0 compile errors, 0 test failures)

## Known Risks & Limitations
- **Local State Only**: Data persistence and authentication are entirely local/in-memory (no real backend security).
- **Cancelled Roadmap**: The `AtlantaFX / LAF` redesign was researched (ATX-00) but blocked/cancelled. The project relies strictly on its highly customized, native JavaFX CSS theme architecture.

## Git State
- **Branch**: `master`
- **Working Tree**: Contains uncommitted documentation updates.
