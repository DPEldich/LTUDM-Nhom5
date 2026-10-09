> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 15: File Priority Map for AI Sessions

To avoid wasting tokens and time reading the entire repository, ChatGPT / AI agents should only read the files necessary for the specific task at hand.

## Always Read (Global Context)
- `docs/technical-handoff/TECHNICAL_HANDOFF_INDEX.md`
- `src/main/java/com/algorithmstudio/util/AppState.java`

## Read for UI / Theme Work
- `src/main/resources/com/algorithmstudio/css/theme.css`
- `src/main/resources/com/algorithmstudio/css/components.css`
- `src/main/java/com/algorithmstudio/util/ThemeManager.java`
- `docs/technical-handoff/09_UI_THEME_SYSTEM.md`

## Read for Graph Work
- `src/main/java/com/algorithmstudio/controller/GraphController.java`
- `src/main/resources/com/algorithmstudio/view/graph.fxml`
- `src/main/java/com/algorithmstudio/component/GraphCanvas.java`
- `src/main/java/com/algorithmstudio/model/GraphRequest.java`
- `docs/technical-handoff/06_GRAPH_CONTRACT.md`

## Read for CPU Scheduling Work
- `src/main/java/com/algorithmstudio/controller/CpuController.java`
- `src/main/resources/com/algorithmstudio/view/cpu.fxml`
- `src/main/java/com/algorithmstudio/component/GanttChartPane.java`
- `src/main/java/com/algorithmstudio/model/CpuRequest.java`
- `docs/technical-handoff/07_CPU_CONTRACT.md`

## Read for Auth / Session Work
- `src/main/java/com/algorithmstudio/controller/LoginController.java`
- `src/main/resources/com/algorithmstudio/view/login.fxml`
- `src/main/java/com/algorithmstudio/model/User.java`
- `docs/technical-handoff/05_AUTH_CONTRACT.md`

## Read for Navigation / Shell Redesign
- `src/main/java/com/algorithmstudio/controller/MainController.java`
- `src/main/resources/com/algorithmstudio/view/main.fxml`
- `docs/technical-handoff/03_FXML_CONTROLLER_CONTRACTS.md`

## Read for Backend / API Integration
- `src/main/java/com/algorithmstudio/service/DemoAlgorithmAdapter.java`
- `src/main/java/com/algorithmstudio/service/AlgorithmClient.java`
