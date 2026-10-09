> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# Technical Handoff Index — Algorithm Studio

## Project Identity
AlgoVisual (Algorithm Studio) is a JavaFX 17 desktop application designed for visual analytics of algorithms. It provides a highly polished, custom-styled interface for testing Shortest Path graphs and CPU Scheduling routines via interactive visualizers (Canvas/Gantt). 

## Current Status
**READY FOR BACKEND INTEGRATION OR DEMO**. All foundational UI, UX, and authentication rebuilding phases are 100% complete and verified. The application runs purely on local, simulated state.

## Stack
- **Language**: Java 17
- **UI Framework**: OpenJFX 17.0.12 (FXML + CSS)
- **Build**: Maven 3+

## Architecture Summary
Monolithic Desktop MVC. `App.java` boots either a separate `Login` scene or the `Main` shell. Navigation inside the shell is handled by `MainController` hot-swapping `.fxml` roots based on events from the `AppState` Singleton. Visual themes are rigorously controlled by atomic CSS injection via `ThemeManager`.

## Active Roadmap
**No active implementation roadmap.** (Project is awaiting the next feature cycle or backend socket integration).

Advanced Input Modal roadmap `docs/TODO.md` (INPUT-00–06) completed and reviewed 2026-10-05. Current input/UI evidence and preserved demo limitations: `docs/ui/input/INPUT_06_FINAL_REVIEW.md`. Explicit validation runners execute 220 checks plus five shell assertion batches; Maven Surefire alone discovers 0 tests.

## Cancelled Roadmap
**LAF / AtlantaFX Experiment**: Cancelled due to high risk against the Java 17 baseline. The project is committed to its current native JavaFX CSS ecosystem.

## Critical Protected Contracts
1. **AppState / Router**: Do not bypass `MainController.showView()` to spawn new JavaFX Stages.
2. **Demo Algorithm Logic**: Local data is simulated in `DemoAlgorithmAdapter`. Do not attempt to force network requests yet.
3. **CSS Atomicity**: Do not use inline styles (`style="..."`); rely entirely on `theme.css` variables.
4. **FXML Bindings**: Do not alter `fx:id` bindings listed in the FXML Matrix without updating controllers.

## Known Limitations
- Data and User profiles are in-memory only (reset on close).
- Graph/CPU algorithm outcomes are mostly hardcoded for the demo paths.
- JUnit testing is currently absent (0 assertions).

## Build Health
- **Command**: `.\mvn.cmd clean compile test`
- **Result**: `[INFO] BUILD SUCCESS` (0 errors, 0 failures)

## Git State
- **Branch**: `master`
- **State**: Clean working tree (with newly generated docs).
- **Latest Checkpoint**: `bc56580 finally UI`

## How ChatGPT Should Resume
Before writing any code in a new session, review:
1. `00_PROJECT_SNAPSHOT.md` (for the big picture)
2. `12_PROTECTED_CONTRACTS.md` (to avoid breaking architecture)
3. `15_AI_SESSION_BOOTSTRAP.md` (to find exact files for the requested task)

---

## Handoff Package Documents
- [00: Project Snapshot](00_PROJECT_SNAPSHOT.md)
- [01: Architecture](01_ARCHITECTURE.md)
- [02: Source Tree](02_SOURCE_TREE.md)
- [03: FXML Controller Contracts](03_FXML_CONTROLLER_CONTRACTS.md)
- [04: Navigation & State](04_NAVIGATION_AND_STATE.md)
- [05: Auth Contract](05_AUTH_CONTRACT.md)
- [06: Graph Contract](06_GRAPH_CONTRACT.md)
- [07: CPU Contract](07_CPU_CONTRACT.md)
- [08: Dataset & Account Contracts](08_DATASET_ACCOUNT_CONTRACT.md)
- [09: UI Theme System](09_UI_THEME_SYSTEM.md)
- [10: Build & Test Runbook](10_BUILD_TEST_RUNBOOK.md)
- [11: Test & Validation Matrix](11_TEST_AND_VALIDATION_MATRIX.md)
- [12: Protected Contracts](12_PROTECTED_CONTRACTS.md)
- [13: Risks & Limitations](13_RISKS_AND_LIMITATIONS.md)
- [14: Roadmap Status](14_ROADMAP_STATUS.md)
- [15: AI Session Bootstrap](15_AI_SESSION_BOOTSTRAP.md)
