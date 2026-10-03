# HANDOVER REPORT: ALGORITHM STUDIO (ALGOVISUAL)
**Dự án môn học:** Lập trình Ứng dụng Mạng  
**Đối tượng bàn giao:** AI tiếp quản (ChatGPT / Claude / Senior Developer)  
**Thời điểm tạo:** 2026-10-02  
**Trạng thái repository tại commit cuối:** `ad32ca6 only UI`  

---

## 0. TL;DR (Tóm tắt nhanh)
- **Bản chất dự án:** Ứng dụng desktop JavaFX trực quan hóa thuật toán (Tìm đường đi ngắn nhất: Dijkstra/A* và Lập lịch CPU: FCFS/SJF/Priority/RR) theo mô hình Client-Server.
- **Tiến độ hiện tại:** Hoàn thành ~40% (Toàn bộ tầng giao diện JavaFX + CSS Tokens + Canvas vẽ đồ thị + Gantt chart đạt 100% độ hoàn thiện; tầng Network Client-Server, Socket, Đa luồng và Database hiện tại là **0%**).
- **Điểm chặn lớn nhất (Blocker):** **Chưa có Socket Server và chưa có Network Client**. Mọi tương tác tính toán đang gọi qua stub `DemoAlgorithmAdapter` chạy giả lập dữ liệu cứng (mock).
- **Việc đầu tiên cần làm ngay:** Xây dựng module `Server` (dùng `ServerSocket` thuần đa luồng), chốt giao thức truyền thông (JSON over TCP với framing `\n`), và viết `SocketAlgorithmClient` thay thế `DemoAlgorithmAdapter`.

---

## 1. Overview & Tech Stack

### 1.1. Tổng quan kiến trúc
- **Tên dự án:** AlgoVisual - Algorithm Studio (`pom.xml:12`)
- **Mục tiêu:** Ứng dụng Desktop Visual Analytics cho bài toán Shortest Path (đồ thị) và CPU Scheduling (lập lịch tiến trình) (`pom.xml:13`).
- **Kiến trúc mục tiêu:** Client – Server (`overview.fxml:39`, `ApiModalController.java:16`).
- **Kiến trúc thực tế hiện tại:** Standalone Client. Phần logic nghiệp vụ và kết nối mạng bị stub hoàn toàn tại tầng Service (`DemoAlgorithmAdapter.java:20`).
- **Pattern UI:** Mô hình MVC (Model - View - Controller) phân tầng bằng JavaFX FXML:
  - **View:** 11 file `.fxml` trong `src/main/resources/com/algorithmstudio/view/` kết hợp CSS styling hiện đại (Glassmorphism / Tailwind-like custom theme).
  - **Controller:** 11 controller trong `com.algorithmstudio.controller.*`.
  - **Model:** 8 class DTO Serializable trong `com.algorithmstudio.model.*`.
  - **Component:** `GraphCanvas.java` (Pane vẽ đồ thị trực quan) và `GanttChartPane.java` (VBox vẽ timeline Gantt).
  - **State Management:** Singleton `AppState.java:15` quản lý phiên người dùng, theme, và sự kiện chuyển view.

### 1.2. Tech Stack & Phiên bản thực tế
- **Ngôn ngữ:** Java 17 (Target & Source: 17, `pom.xml:17-18`, `pom.xml:66-67`).
- **UI Framework:** OpenJFX 17.0.12 (`pom.xml:19`):
  - `javafx-controls:17.0.12` (`pom.xml:25-28`)
  - `javafx-fxml:17.0.12` (`pom.xml:31-34`)
  - `javafx-graphics:17.0.12` (`pom.xml:39-42`)
  - `javafx-swing:17.0.12` (`pom.xml:46-49`)
- **JSON Serialization:** Google Gson 2.10.1 (`pom.xml:53-56`).
- **Build Tool:** Apache Maven (Wrapper `mvn.cmd`, trỏ tới NetBeans bundled Maven `C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd`).
- **Build Plugins:**
  - `maven-compiler-plugin:3.11.0` (`pom.xml:62-70`)
  - `javafx-maven-plugin:0.0.8` (`pom.xml:74-86`, MainClass: `com.algorithmstudio.App`).
- **Thư viện bên thứ ba khác:** Không dùng thêm UI framework ngoài (không dùng ControlsFX hay MaterialFX). Các icon Lucide được dựng bằng SVG path thuần thông qua `IconHelper.java:17-130`.
- **Thư viện Mạng:** `NOT FOUND` (Chưa có bất kỳ dependency nào về socket/HTTP/Netty).
- **Thư viện Kiểm thử:** `NOT FOUND` (Không có JUnit trong `pom.xml`).
- **Database / Storage:** `NOT FOUND` (Dữ liệu tài khoản lưu in-memory trong `AppState.java:18`).

### 1.3. Tình trạng Modularization
- `module-info.java`: `NOT FOUND` (Dự án đang dùng Classpath truyền thống, không cấu hình Java 9+ JPMS modularity).
- Nhờ class bootstrap `Launcher.java:7-11` gọi `App.main(args)`, ứng dụng có thể chạy trực tiếp từ IDE hoặc fat-jar mà không gặp lỗi "JavaFX runtime components are missing".

### 1.4. Đối chiếu ràng buộc môn học "Lập trình Ứng dụng Mạng"
- **Framework mạng:** Hiện tại mã nguồn tuân thủ tốt vì chưa dùng Spring/Netty. Dự án sẵn sàng để tích hợp `java.net.Socket` và `java.net.ServerSocket` thuần.
- **Ràng buộc:** Cần đảm bảo khi viết server tiếp theo, không tự ý đưa Spring Boot/Netty vào nếu đề bài yêu cầu Socket API thuần của JDK (`java.net.*`).

---

## 2. Cách chạy dự án

### 2.1. Yêu cầu môi trường
- **JDK:** OpenJDK 17 trở lên (đã kiểm tra tương thích với javac debug target 17).
- **Maven:** 3.6+ (hoặc dùng `.\mvn.cmd` có sẵn trên máy Windows).
- **OS:** Đã kiểm thử trên Windows 11 (PowerShell/pwsh).

### 2.2. Lệnh Build và Chạy Client
- **Biên dịch mã nguồn:**
  ```powershell
  .\mvn.cmd clean compile
  ```
- **Chạy ứng dụng JavaFX:**
  ```powershell
  .\mvn.cmd javafx:run
  ```
  *Hoặc chạy class bootstrap:*
  ```powershell
  java -cp "target/classes;target/dependency/*" com.algorithmstudio.Launcher
  ```
- **Chạy Server:**
  `NOT FOUND` (Server backend chưa tồn tại trong repo).

### 2.3. Cấu hình & Thông tin kết nối
- **Main Class JavaFX:** `com.algorithmstudio.App` (`pom.xml:82`, `App.java:15`).
- **Bootstrap Main Class:** `com.algorithmstudio.Launcher` (`Launcher.java:7`).
- **Port / Host:** Chưa cấu hình (Chưa có file `.properties` hay `.env`).

### 2.4. Kết quả kiểm tra chạy thực tế (Actual Run Log)
- **Lệnh thực hiện:** `.\mvn.cmd clean compile`
- **Mã thoát (Exit code):** `0`
- **Output log nguyên văn:**
  ```text
  [INFO] Scanning for projects...
  [INFO] ------------------< com.algorithmstudio:algo-visual >-------------------
  [INFO] Building AlgoVisual - Algorithm Studio 1.0.0
  [INFO]   from pom.xml
  [INFO] --------------------------------[ jar ]---------------------------------
  [INFO] --- clean:3.2.0:clean (default-clean) @ algo-visual ---
  [INFO] Deleting D:\AlgoVisual\target
  [INFO] --- resources:3.3.1:resources (default-resources) @ algo-visual ---
  [INFO] Copying 17 resources from src\main\resources to target\classes
  [INFO] --- compiler:3.11.0:compile (default-compile) @ algo-visual ---
  [INFO] Changes detected - recompiling the module! :source
  [INFO] Compiling 29 source files with javac [debug target 17] to target\classes
  [INFO] ------------------------------------------------------------------------
  [INFO] BUILD SUCCESS
  [INFO] ------------------------------------------------------------------------
  [INFO] Total time:  4.000 s
  ```
- **Lệnh thực hiện:** `.\mvn.cmd test`
- **Output:** `[INFO] No tests to run. BUILD SUCCESS.` (Do không có thư mục `src/test`).

---

## 3. Directory Map

```text
D:\AlgoVisual
├── pom.xml                                  # File cấu hình Maven (90 dòng) [CODE-READ]
├── mvn.cmd                                  # Script gọi Maven local (3 dòng) [CODE-READ]
├── UI.html                                  # Bản prototype HTML/CSS tham chiếu thiết kế UI (430 dòng) [CODE-READ]
└── src\main
    ├── java\com\algorithmstudio
    │   ├── App.java                         # JavaFX Application entry, chuyển Scene Login <-> Main (94 dòng) [CODE-READ]
    │   ├── Launcher.java                    # Wrapper main class vượt rào cản JPMS (12 dòng) [CODE-READ]
    │   ├── SnapshotLanding.java             # File rỗng (0 bytes, 1 dòng) [MOCKED/UNUSED]
    │   │
    │   ├── component
    │   │   ├── GanttChartPane.java          # Component tùy biến vẽ timeline Gantt chart CPU (117 dòng) [CODE-READ]
    │   │   └── GraphCanvas.java             # Component vẽ các node, edge, weight và highlight đường đi (133 dòng) [CODE-READ]
    │   │
    │   ├── controller
    │   │   ├── AccountController.java       # Điều khiển màn hình quản lý tài khoản & hồ sơ (138 dòng) [CODE-READ]
    │   │   ├── ApiModalController.java      # Modal hiển thị tài liệu hợp đồng API (62 dòng) [CODE-READ]
    │   │   ├── AuthModalController.java     # Modal đăng nhập/đăng ký dạng popup (198 dòng) [CODE-READ]
    │   │   ├── CpuController.java           # Điều khiển màn hình lập lịch CPU (266 dòng) [CODE-READ]
    │   │   ├── DatasetsController.java      # Điều khiển kho dataset mẫu (59 dòng) [CODE-READ]
    │   │   ├── GraphController.java         # Điều khiển màn hình thuật toán đồ thị (259 dòng) [CODE-READ]
    │   │   ├── LandingController.java       # Màn hình Splash/Landing banner (81 dòng) [CODE-READ]
    │   │   ├── LoginController.java         # Màn hình đăng nhập/đăng ký độc lập (173 dòng) [CODE-READ]
    │   │   ├── MainController.java          # Shell chính: sidebar, topbar, navigation cache (405 dòng) [CODE-READ]
    │   │   ├── OverviewController.java      # Màn hình Dashboard tổng quan (54 dòng) [CODE-READ]
    │   │   └── UpdateModalController.java   # Modal chỉnh sửa thông tin User (119 dòng) [CODE-READ]
    │   │
    │   ├── model
    │   │   ├── CpuRequest.java              # DTO yêu cầu lập lịch CPU (58 dòng) [CODE-READ]
    │   │   ├── CpuResponse.java             # DTO kết quả lập lịch CPU từ server (98 dòng) [CODE-READ]
    │   │   ├── GanttSegment.java            # DTO một đoạn thời gian trên Gantt (50 dòng) [CODE-READ]
    │   │   ├── GraphRequest.java            # DTO yêu cầu tìm đường đi ngắn nhất (78 dòng) [CODE-READ]
    │   │   ├── GraphResponse.java           # DTO kết quả đường đi ngắn nhất (88 dòng) [CODE-READ]
    │   │   ├── ProcessMetric.java           # DTO số liệu từng tiến trình (76 dòng) [CODE-READ]
    │   │   ├── ProcessTask.java             # DTO tiến trình đầu vào (56 dòng) [CODE-READ]
    │   │   └── User.java                    # DTO thực thể người dùng (89 dòng) [CODE-READ]
    │   │
    │   ├── service
    │   │   ├── AlgorithmClient.java         # Interface định nghĩa dịch vụ giải thuật (33 dòng) [CODE-READ]
    │   │   └── DemoAlgorithmAdapter.java    # Stub giả lập kết quả thuật toán phía client (152 dòng) [MOCKED]
    │   │
    │   └── util
    │       ├── AppState.java                # Quản lý Global State, User session, Observer listeners (124 dòng) [CODE-READ]
    │       ├── IconHelper.java              # Bộ nạp vector icon SVG Lucide (131 dòng) [CODE-READ]
    │       └── ThemeManager.java            # Bộ chuyển đổi CSS Light/Dark theme (48 dòng) [CODE-READ]
    │
    └── resources\com\algorithmstudio
        ├── css
        │   ├── app.css                      # CSS chính định kiểu toàn bộ giao diện (795 dòng) [CODE-READ]
        │   ├── theme-dark.css               # Bộ biến màu Dark theme (35 dòng) [CODE-READ]
        │   ├── theme-light.css              # Bộ biến màu Light theme (35 dòng) [CODE-READ]
        │   └── variables.css                # Phông chữ và biến kích thước (10 dòng) [CODE-READ]
        ├── images
        │   ├── graph-hero.jpg               # Hình ảnh nền banner (350 KB) [CODE-READ]
        │   └── graph-hero.png               # Hình ảnh nền banner trong suốt (622 KB) [CODE-READ]
        └── view
            ├── account.fxml                 # Giao diện hồ sơ và thao tác user (169 dòng) [CODE-READ]
            ├── api_modal.fxml               # Popup hợp đồng API REST giả lập (37 dòng) [CODE-READ]
            ├── auth_modal.fxml              # Popup đăng nhập / đăng ký (108 dòng) [CODE-READ]
            ├── cpu.fxml                     # Giao diện giải thuật CPU & bảng Gantt (181 dòng) [CODE-READ]
            ├── datasets.fxml                # Giao diện danh mục dataset có sẵn (87 dòng) [CODE-READ]
            ├── graph.fxml                   # Giao diện giải thuật đồ thị & canvas (186 dòng) [CODE-READ]
            ├── landing.fxml                 # Giao diện banner khởi động (19 dòng) [CODE-READ]
            ├── login.fxml                   # Giao diện màn hình đăng nhập chính (120 dòng) [CODE-READ]
            ├── main.fxml                    # Khung sườn ứng dụng chính (109 dòng) [CODE-READ]
            ├── overview.fxml                # Dashboard số liệu tổng quan (150 dòng) [CODE-READ]
            └── update_modal.fxml            # Popup cập nhật thông tin user (63 dòng) [CODE-READ]
```

---

## 4. Feature Matrix

| Nhóm chức năng | Tên màn hình / luồng | Nhãn trạng thái | Bằng chứng mã nguồn | Ghi chú & Chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **Xác thực** | Màn hình Đăng nhập riêng | `[CODE-READ]` | `App.java:35-53`, `login.fxml:1-120`, `LoginController.java:114-134` | Kiểm tra tài khoản qua danh sách in-memory trong `AppState.java:18`. Chưa có mạng. |
| **Xác thực** | Đăng ký tài khoản mới | `[CODE-READ]` | `LoginController.java:136-161`, `login.fxml:68-115` | Thêm vào `AppState.getUsers()`. Tự động pre-fill vào form login. |
| **Xác thực** | Modal Đăng nhập / Đăng ký | `[CODE-READ]` | `auth_modal.fxml:1-108`, `AuthModalController.java:125-175` | Modal popup dự phòng khi người dùng chưa đăng nhập bên trong `main.fxml`. |
| **Xác thực** | Đăng xuất | `[CODE-READ]` | `App.java:81-84`, `MainController.java:386-389` | Xóa `currentUser`, chuyển Stage về lại `login.fxml`. |
| **Điều hướng** | Shell chính & Sidebar | `[CODE-READ]` | `main.fxml:14-66`, `MainController.java:96-102` | Chuyển đổi giữa 6 tab (`landing`, `overview`, `graph`, `cpu`, `datasets`, `account`). Có cache `viewCache`. |
| **Điều hướng** | Thu gọn Sidebar (Collapse) | `[CODE-READ]` | `MainController.java:302-348`, `main.fxml:14` | Thay đổi kích thước sidebar từ 256px -> 72px, ẩn nhãn, bật tooltip. |
| **Giao diện** | Đổi chủ đề Sáng / Tối | `[CODE-READ]` | `ThemeManager.java:17-46`, `MainController.java:107-113` | Nạp đè `theme-light.css` hoặc `theme-dark.css` vào Scene stylesheet. |
| **Đồ thị** | Nhập thông số & JSON Payload | `[CODE-READ]` | `graph.fxml:71-104`, `GraphController.java:179-216` | Hỗ trợ parse JSON mảng các cạnh `["A","B",4]` và danh sách đỉnh. |
| **Đồ thị** | Đọc file dữ liệu đồ thị | `[CODE-READ]` | `GraphController.java:126-142`, `graph.fxml:67` | Sử dụng `FileChooser` mở file `.txt`, `.json`, `.xml` đưa vào textarea. |
| **Đồ thị** | Giải Shortest Path | `[MOCKED]` | `GraphController.java:160-176`, `DemoAlgorithmAdapter.java:23-63` | Nếu từ A -> L trả về đường đi cứng `A->C->E->F->H->I->J->L`, cost 16. Chưa kết nối Socket. |
| **Đồ thị** | Vẽ đồ thị tương tác | `[CODE-READ]` | `GraphCanvas.java:50-125` | Vẽ cạnh, nhãn trọng số, node tròn, highlight đường đi màu xanh. Tọa độ node đang fix cứng A..L. |
| **Đồ thị** | Xuất ảnh đồ thị PNG | `[CODE-READ]` | `GraphController.java:234-249`, `GraphCanvas.java:127-131` | Dùng snapshot JavaFX và `ImageIO.write` xuất file PNG ra ổ đĩa. |
| **Lập lịch CPU** | Chọn thuật toán (ToggleGroup) | `[CODE-READ]` | `cpu.fxml:62-73`, `CpuController.java:127-139` | 4 thuật toán: FCFS, SJF, Priority, Round Robin. |
| **Lập lịch CPU** | Chạy lập lịch CPU | `[MOCKED]` | `CpuController.java:156-174`, `DemoAlgorithmAdapter.java:66-150` | RR quantum 3 trả về dữ liệu mẫu cố định 10 segments; các trường hợp khác chạy mô phỏng FCFS cục bộ. |
| **Lập lịch CPU** | Hiển thị Giản đồ Gantt | `[CODE-READ]` | `GanttChartPane.java:36-115`, `cpu.fxml:119` | Thanh tiến trình chia tỉ lệ theo makespan, có trục số thời gian bên dưới. |
| **Lập lịch CPU** | Bảng số liệu tiến trình | `[CODE-READ]` | `CpuController.java:101-107`, `cpu.fxml:166-179` | `TableView` hiển thị Process, Arrival, Burst, Priority, Completion, Waiting. |
| **Lập lịch CPU** | Xuất báo cáo CSV | `[CODE-READ]` | `CpuController.java:225-256`, `cpu.fxml:163` | Ghi danh sách tiến trình và metrics ra file `.csv`. |
| **Datasets** | Xem danh mục mẫu | `[CODE-READ]` | `datasets.fxml:37-83`, `DatasetsController.java:42-43` | Nhấn "Chạy" chuyển sang màn hình `graph` hoặc `cpu`. |
| **Datasets** | Thêm / Lưu / Chia sẻ dataset | `[MOCKED]` | `DatasetsController.java:45-56` | Bấm nút chỉ hiện popup Alert báo tính năng cần kết nối Socket Server. |
| **Tài khoản** | Cập nhật hồ sơ User | `[CODE-READ]` | `UpdateModalController.java:71-110`, `update_modal.fxml:1-63` | Thay đổi họ tên, ngày sinh, mật khẩu trong session hiện tại. |
| **Mạng** | Client-Server Socket IO | `[MISSING]` | `DemoAlgorithmAdapter.java:11-19`, `AlgorithmClient.java:11` | Chưa có socket client, chưa có thread kết nối ngầm. |
| **Mạng** | Backend Server Socket | `[MISSING]` | Toàn bộ repo: `ServerSocket` `NOT FOUND` | Chưa có module server lắng nghe cổng TCP. |

---

## 5. Mock / Hardcode / Hack Registry

| # | Vị trí (File:Line) | Phân loại | Đoạn mã / Giá trị trích lục | Cần thay thế bằng gì |
| :-: | :--- | :--- | :--- | :--- |
| **1** | `DemoAlgorithmAdapter.java:45-52` | **Hardcoded Path Result** | `if ("A".equals(request.getSource()) && "L".equals(request.getDestination())) { path = List.of("A", "C", "E", "F", "H", "I", "J", "L"); totalCost = 16; }` | Thay bằng luồng gửi `GraphRequest` qua TCP Socket tới Server; Server chạy thuật toán Dijkstra/A* thật và trả về `GraphResponse`. |
| **2** | `DemoAlgorithmAdapter.java:84-106` | **Hardcoded CPU Schedule** | `if ("RR".equalsIgnoreCase(request.getAlgorithm()) && processes.size() == 6 && quantum == 3) { List<GanttSegment> segments = List.of(...); return new CpuResponse(...); }` | Thay bằng luồng gửi `CpuRequest` qua TCP Socket tới Server; Server chạy bộ lập lịch Round Robin / SJF / Priority thật và trả về kết quả. |
| **3** | `DemoAlgorithmAdapter.java:109-129` | **Mock Fallback Logic** | Fallback chỉ sắp xếp theo arrival rồi cộng dồn burst như FCFS đơn giản, bỏ qua logic preemptive hoặc priority. | Xóa toàn bộ logic này khỏi Client; đưa logic tính toán về phía Server. |
| **4** | `AppState.java:30-32` | **Hardcoded Demo Account** | `User demo = new User("demo", "<REDACTED_PASSWORD>", "Tài khoản Demo", "Chưa cập nhật", ""); users.add(demo);` | Thay bằng Database (SQLite / MySQL) hoặc User file trên Server; Client thực hiện xác thực qua Socket (`AUTH_LOGIN`). |
| **5** | `LoginController.java:90-91`, `AuthModalController.java:92-93` | **Hardcoded Form Credentials** | `loginUsername.setText("demo"); loginPassword.setText("<REDACTED_PASSWORD>");` | Xóa pre-fill mật khẩu khi triển khai production/demo chính thức; chỉ giữ lại trường trống. |
| **6** | `GraphCanvas.java:27-39` | **Hardcoded Node Positions** | `NODE_POSITIONS.put("A", new double[]{90, 120}); ... NODE_POSITIONS.put("L", new double[]{1085, 500});` | Bổ sung thuật toán bố cục đồ thị tự động (Force-directed layout hoặc Spring layout) hoặc cho phép client kéo thả node trực tiếp trên Canvas. |
| **7** | `DatasetsController.java:51-57` | **Mock Alert Button Handler** | `alert.setContentText("Tính năng lưu và chia sẻ bộ dữ liệu trực tuyến sẽ được đồng bộ khi kết nối với Java Socket Server / Database.");` | Thay bằng message `DATASET_SAVE` và `DATASET_LIST` gửi qua Socket để lưu trữ trên Server. |
| **8** | `OverviewController.java:74-87`, `overview.fxml:74-87` | **Hardcoded UI Metric Labels** | Đỉnh: 12, Cạnh: 18, Chi phí: 16, Tiến trình: 6, TG chờ TB: 6.8 | Ràng buộc ObservableProperties với lịch sử các lần chạy gần nhất từ `AppState`. |
| **9** | `main.fxml:46` | **Hardcoded Server Status** | `<Label fx:id="serverStatusText" text="API Server sẵn sàng" />` | Thay bằng trạng thái socket kết nối thực tế (`Connected`, `Connecting`, `Disconnected`) theo cơ chế Heartbeat định kỳ. |
| **10** | `ApiModalController.java:31-53` | **Inconsistent Contract Mock** | Hiển thị HTTP REST `POST /api/graph/shortest-path` với format cạnh `{"from":"A","to":"B","weight":4}`, lệch với format code `["A","B",4]`. | Thống nhất sang hợp đồng gói tin TCP Socket tiêu chuẩn của dự án. |
| **11** | `SnapshotLanding.java:1` | **Empty Source File** | File có kích thước 0 bytes, không chứa class nào. | Xóa bỏ hoặc implement nếu có mục đích riêng. |

---

## 6. UI ↔ Network Integration Seams (Điểm đấu nối cốt lõi)

Bảng này mô tả chính xác từng thao tác trên giao diện, hàm Controller hiện tại, hàm stub đang thế chỗ, cấu trúc thông điệp cần gửi đi, phản hồi mong đợi và cách đồng bộ luồng về giao diện JavaFX.

| Hành động UI (`fx:id` / event trong `.fxml`) | Controller.method:dòng | Hàm Service/Client hiện tại (Stub) | Message cần gửi qua Socket | Response / Event mong đợi | Thành phần UI được cập nhật | Luồng thực thi hiện tại & Hướng khắc phục |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Nút "Gửi yêu cầu" (Graph)**<br>`btnGraphRun` (`graph.fxml:108`) | `GraphController.handleRun()`<br>(`GraphController.java:160`) | `algorithmClient.solveShortestPath(req)`<br>(`DemoAlgorithmAdapter.java:23`) | `COMMAND: SOLVE_GRAPH`<br>Payload: `GraphRequest` (nodes, edges, source, dest, algorithm) | `STATUS: OK`<br>Payload: `GraphResponse` (path, totalCost) | `graphNodeCount`, `graphEdgeCount`, `graphCost`, `resultPath`, `graphCanvas.renderGraph()` | **Hiện tại:** Chạy trực tiếp trên JavaFX Application Thread qua `Platform.runLater` rỗng (`GraphController.java:164`).<br>**Cần đổi:** Chạy trên `Task<GraphResponse>` hoặc `CompletableFuture` ở luồng nền; khi có kết quả mới gọi `Platform.runLater()` cập nhật UI. |
| **Nút "Gửi yêu cầu" (CPU)**<br>`btnCpuRun` (`cpu.fxml:103`) | `CpuController.handleRun()`<br>(`CpuController.java:156`) | `algorithmClient.scheduleCpu(req)`<br>(`DemoAlgorithmAdapter.java:66`) | `COMMAND: SCHEDULE_CPU`<br>Payload: `CpuRequest` (algorithm, quantum, priorityMode, processes) | `STATUS: OK`<br>Payload: `CpuResponse` (segments, metrics, avgWait, avgComp, makespan) | `tableCpu` (`tableData`), `ganttChartPane.renderGantt()`, các label số liệu trung bình | **Hiện tại:** Chạy trực tiếp trên JavaFX Application Thread qua `Platform.runLater` rỗng (`CpuController.java:160`).<br>**Cần đổi:** Chuyển network I/O sang Background Thread, dùng `Platform.runLater()` khi vẽ Gantt & Table. |
| **Nút "Đăng nhập"**<br>`btnSubmitLogin`<br>(`login.fxml:59`, `auth_modal.fxml:49`) | `LoginController.handleLogin()`<br>(`LoginController.java:114`) | Tra cứu in-memory `AppState.findUser()`<br>(`AppState.java:60`) | `COMMAND: AUTH_LOGIN`<br>Payload: `{"username":"...", "password":"..."}` | `STATUS: OK`<br>Payload: `User` entity (fullName, gender, dob) | `msgLogin`, chuyển Scene sang `App.showMainView()` hoặc đóng modal | **Hiện tại:** Synchronous JavaFX Thread.<br>**Cần đổi:** Gửi socket request bất đồng bộ, khóa nút `btnSubmitLogin`, nhận kết quả thành công mới chuyển màn hình. |
| **Nút "Đăng ký"**<br>`btnSubmitRegister`<br>(`login.fxml:109`, `auth_modal.fxml:99`) | `LoginController.handleRegister()`<br>(`LoginController.java:136`) | Thêm vào `AppState.addUser()`<br>(`AppState.java:56`) | `COMMAND: AUTH_REGISTER`<br>Payload: `User` DTO đầy đủ | `STATUS: OK / CREATED`<br>Payload: `{"message":"Success"}` | `msgRegister`, chuyển active tab sang `tabLogin` | **Hiện tại:** Synchronous JavaFX Thread.<br>**Cần đổi:** Chạy nền, kiểm tra trùng lặp trên Server/DB trước khi phản hồi. |
| **Nút "Lưu thay đổi" (User)**<br>`btnSave`<br>(`update_modal.fxml:59`) | `UpdateModalController.handleSave()`<br>(`UpdateModalController.java:71`) | Sửa trực tiếp object `currentUser`<br>(`UpdateModalController.java:98`) | `COMMAND: UPDATE_PROFILE`<br>Payload: `User` DTO cập nhật | `STATUS: OK`<br>Payload: `User` mới | `msgStatus`, `AppState.notifyUserListeners()` cập nhật avatar & tên ở topbar/sidebar | **Hiện tại:** Synchronous JavaFX Thread.<br>**Cần đổi:** Gửi request cập nhật sang Server, nhận xác nhận rồi mới update `AppState`. |
| **Nút "Thêm/Chia sẻ dataset"**<br>`btnAddGraphDataset`, v.v.<br>(`datasets.fxml:34, 51`) | `DatasetsController.showNotice()`<br>(`DatasetsController.java:51`) | Hiển thị Dialog `Alert` thông báo tĩnh | `COMMAND: SAVE_DATASET` / `FETCH_DATASETS` | Danh sách dataset mẫu lưu trữ trên server | Danh sách Card hiển thị trong `datasets.fxml` | **Hiện tại:** Chưa có hàm service.<br>**Cần tạo:** `DatasetService` gọi qua Socket. |

---

## 7. Protocol & Data Contracts

### 7.1. Đặc tả tầng truyền tải (Transport & Framing)
- **Giao thức khuyến nghị:** TCP Socket thuần (`java.net.Socket`, `java.net.ServerSocket`).
- **Encoding:** UTF-8 String (đảm bảo hiển thị đúng tiếng Việt có dấu cho tên người dùng và nhãn đồ thị).
- **Framing (Đóng gói ranh giới bản tin):**
  - Khuyến nghị dùng **Line-delimited JSON (NDJSON)**: Mỗi message gói gọn trong một dòng kết thúc bằng ký tự ngắt dòng `\n`.
  - Phía nhận đọc qua `BufferedReader.readLine()` và gửi qua `BufferedWriter.write(json + "\n"); bw.flush()`.
  - Cách tiếp cận này loại bỏ hoàn toàn vấn đề dính gói / phân mảnh gói (stream fragmentation) trong TCP, đồng thời dễ dàng debug và kiểm thử bằng `netcat` (`nc`) hoặc `telnet`.

### 7.2. Phong bì giao thức chung (Envelope / Header Format)
Mọi bản tin giữa Client và Server nên được bọc trong một envelope chuẩn:
```json
{
  "action": "SOLVE_GRAPH | SCHEDULE_CPU | LOGIN | REGISTER | UPDATE_USER | HEARTBEAT",
  "requestId": "uuid-string-optional",
  "status": "SUCCESS | ERROR",
  "message": "Chi tiết lỗi nếu status là ERROR",
  "data": { ... }
}
```

### 7.3. Danh sách Payload Schemas thực tế (Trích từ Model class)

#### (1) Bài toán Tìm đường đi ngắn nhất (Shortest Path)
- **Hướng:** Client → Server (`GraphRequest.java:10-17`) `[IMPLEMENTED TRONG MODEL]`
  ```json
  {
    "algorithm": "Dijkstra",
    "mode": "Undirected",
    "source": "A",
    "destination": "L",
    "nodes": ["A","B","C","D","E","F","G","H","I","J","K","L"],
    "edges": [
      ["A","B",4],
      ["A","C",2],
      ["B","D",5]
    ]
  }
  ```
- **Hướng:** Server → Client (`GraphResponse.java:10-18`) `[IMPLEMENTED TRONG MODEL]`
  ```json
  {
    "algorithm": "Dijkstra",
    "nodes": ["A","B","C","D","E","F","G","H","I","J","K","L"],
    "edges": [
      ["A","B",4],
      ["A","C",2]
    ],
    "source": "A",
    "destination": "L",
    "path": ["A","C","E","F","H","I","J","L"],
    "totalCost": 16
  }
  ```

#### (2) Bài toán Lập lịch CPU (CPU Scheduling)
- **Hướng:** Client → Server (`CpuRequest.java:10-15`, `ProcessTask.java:8-13`) `[IMPLEMENTED TRONG MODEL]`
  ```json
  {
    "algorithm": "RR",
    "quantum": 3,
    "priorityMode": "Lower number = higher priority",
    "processes": [
      {"name": "P1", "arrival": 0, "burst": 5, "priority": 2},
      {"name": "P2", "arrival": 1, "burst": 3, "priority": 1}
    ]
  }
  ```
- **Hướng:** Server → Client (`CpuResponse.java:10-19`, `GanttSegment.java:8-12`, `ProcessMetric.java:8-15`) `[IMPLEMENTED TRONG MODEL]`
  ```json
  {
    "algorithm": "Round Robin",
    "quantum": 3,
    "segments": [
      {"name": "P1", "start": 0, "end": 3},
      {"name": "P2", "start": 3, "end": 6}
    ],
    "metrics": [
      {"processName": "P1", "arrival": 0, "burst": 5, "priority": 2, "completion": 13, "waiting": 8},
      {"processName": "P2", "arrival": 1, "burst": 3, "priority": 1, "completion": 6, "waiting": 2}
    ],
    "avgWait": 6.8,
    "avgCompletion": 17.7,
    "throughput": 0.24,
    "makespan": 25
  }
  ```

#### (3) Xác thực & Người dùng (Authentication & User)
- **User DTO:** (`User.java:8-14`) `[IMPLEMENTED TRONG MODEL]`
  ```json
  {
    "username": "demo",
    "password": "<REDACTED_PASSWORD>",
    "fullName": "Tài khoản Demo",
    "gender": "Nam",
    "dob": "2000-01-01"
  }
  ```

### 7.4. Mâu thuẫn hợp đồng (Contract Inconsistency) cần lưu ý
- Trong file `ApiModalController.java:38-41`, giao diện hiển thị mẫu cạnh là một mảng object: `[{"from":"A","to":"B","weight":4}]`. Tuy nhiên, trong code Java `GraphRequest.java:16` và `GraphController.java:204`, mảng cạnh thực tế là mảng các phần tử: `[["A","B",4]]`.  
- **Khuyến nghị:** Thống nhất dùng mảng `[["A","B",4]]` để giảm thiểu overhead kích thước gói tin qua mạng và đồng bộ hoàn toàn với logic parse hiện có của `GraphController.java:195-208`.

---

## 8. Gap Analysis (Khoảng cách kỹ thuật)

So sánh giữa hiện trạng codebase và các kiến thức chuẩn môn **Lập trình Ứng dụng Mạng**:

### 8.1. Phía Server
- **Mô hình đồng thời (Concurrency Model):** `[MISSING]`. Hiện chưa có class server. Cần xây dựng mô hình **Thread-per-Client** (mỗi client kết nối sinh một luồng xử lý riêng) hoặc dùng **`ExecutorService` Thread Pool** để quản lý tài nguyên bền vững, tránh kiệt sức luồng (DoS) khi nhiều client mở kết nối đồng thời.
- **Quản lý danh sách Client:** `[MISSING]`. Cần một `ClientManager` an toàn luồng (dùng `CopyOnWriteArrayList` hoặc `ConcurrentHashMap`) để lưu trữ active sockets phục vụ broadcast/monitoring nếu cần.
- **Xử lý ngắt kết nối đột ngột:** `[MISSING]`. Server cần bọc `try-catch (IOException)` khi đọc socket stream; khi client tắt app hoặc rớt mạng (`Connection reset`), server phải log và giải phóng socket gọn gàng trong khối `finally`.

### 8.2. Phía Client
- **Phân tách luồng giao diện (UI Thread vs Network Thread):** `[MISSING]`. Hiện tại các lời gọi `algorithmClient.solveShortestPath()` và `scheduleCpu()` nằm trực tiếp trong event handler của JavaFX Application Thread. Mặc dù có bọc `Platform.runLater()` (`GraphController.java:164`), việc này không tạo luồng mới mà chỉ đẩy tác vụ vào cuối hàng đợi giao diện. Nếu socket bị trễ (network lag) hoặc server tính toán lâu, **toàn bộ giao diện JavaFX sẽ bị đơ (Freezing/Not Responding)**.
- **Đóng kết nối khi tắt App:** `[MISSING]`. Chưa có `stage.setOnCloseRequest(...)` trong `App.java` để ngắt socket và shutdown background thread pool.
- **Rò rỉ tài nguyên luồng:** Cần đảm bảo các luồng mạng nền được set `setDaemon(true)` để không ngăn JVM tắt khi người dùng đóng cửa sổ.

### 8.3. Tầng Giao thức mạng
- **Stream Boundary & Framing:** `[MISSING]`. Chưa có parser xử lý TCP byte stream. Cần cài đặt phân tách dòng `\n`.
- **Timeout & Keep-Alive:** `[MISSING]`. Cần cấu hình `socket.setSoTimeout(10000)` (10 giây) để phát hiện server chết hoặc treo, tránh việc client đứng đợi vô tận ở `in.readLine()`.
- **Heartbeat & Trạng thái kết nối:** `[MOCKED]`. Đèn trạng thái `serverStatusDot` trên sidebar (`main.fxml:45`) đang hiển thị tĩnh. Cần một background timer gửi heartbeat `PING` định kỳ 5 giây để cập nhật nhãn "Đã kết nối" hoặc "Mất kết nối".

### 8.4. Kiểm thử & Khả năng demo
- **Độc lập và khả năng Demo Wireshark:** Hiện tại chưa có gói tin thực nào chạy trên loopback (`127.0.0.1`), không thể bắt gói bằng Wireshark. Khi chuyển sang Socket TCP, giảng viên có thể bật Wireshark lọc `tcp.port == 8888` để xem trực tiếp các frame JSON payload.
- **Unit Test:** `[MISSING]` (Chưa có test tự động cho thuật toán hoặc kết nối).

---

## 9. Action Plan cho AI tiếp theo `[PROPOSED]`

Kế hoạch từng bước để AI kế tiếp triển khai hoàn chỉnh đồ án mạng mà không phá vỡ UI hiện có:

```mermaid
graph TD
    Step1[1. Định nghĩa Protocol & Message Envelope] --> Step2[2. Xây dựng Server Socket Đa luồng]
    Step2 --> Step3[3. Viết SocketAlgorithmClient chạy nền phía Client]
    Step3 --> Step4[4. Đấu nối Socket vào Controllers thay cho Mock]
    Step4 --> Step5[5. Hoàn thiện Heartbeat & Quản lý Tài khoản qua Socket]
```

### Bước 1: Định nghĩa Protocol & Serialization Helper
- **Mục tiêu:** Tạo lớp wrapper thống nhất cấu trúc bản tin qua lại giữa Client và Server.
- **File cần tạo:**
  - `com.algorithmstudio.network.ProtocolMessage` (Chứa `action`, `status`, `dataJson`).
  - `com.algorithmstudio.network.NetworkConfig` (Chứa `DEFAULT_HOST = "localhost"`, `DEFAULT_PORT = 8888`).
- **Phụ thuộc:** Không.
- **Tiêu chí hoàn thành:** Test serialize/deserialize một chuỗi JSON có đuôi `\n` bằng Gson thành công.

### Bước 2: Xây dựng Server Skeleton độc lập
- **Mục tiêu:** Tạo Server socket đa luồng độc lập, có thể chạy bằng lệnh `java` hoặc Maven profile, lắng nghe trên cổng 8888.
- **File cần tạo:**
  - `com.algorithmstudio.server.AlgorithmServer` (Chứa `ServerSocket`, vòng lặp `accept()`, Thread Pool).
  - `com.algorithmstudio.server.ClientHandler` (`Runnable`, đọc `readLine()`, gọi thuật toán, phản hồi).
  - `com.algorithmstudio.server.solver.DijkstraSolver` (Thuật toán tìm đường đi ngắn nhất thật).
  - `com.algorithmstudio.server.solver.CpuScheduler` (Thuật toán FCFS, SJF, Priority, Round Robin thật).
- **Phụ thuộc:** Bước 1.
- **Gỡ mục Mock Registry:** #1, #2, #3.
- **Tiêu chí hoàn thành:** Chạy Server, dùng công cụ dòng lệnh gửi chuỗi JSON và nhận phản hồi chính xác:
  ```powershell
  echo '{"action":"SOLVE_GRAPH","data":{...}}' | ncat localhost 8888
  ```

### Bước 3: Xây dựng Network Client bất đồng bộ cho JavaFX
- **Mục tiêu:** Hiện thực hóa interface `AlgorithmClient` sử dụng `java.net.Socket`, gửi/nhận dữ liệu trên luồng riêng biệt, không block UI.
- **File cần tạo/sửa:**
  - Tạo `com.algorithmstudio.service.SocketAlgorithmClient implements AlgorithmClient`.
  - Hỗ trợ cơ chế Request-Response hoặc Callback listener.
  - Cài đặt `socket.setSoTimeout(8000)`.
- **Phụ thuộc:** Bước 1, Bước 2.
- **Tiêu chí hoàn thành:** Viết một hàm main kiểm thử kết nối từ client tới server mà không ném `ConnectException`.

### Bước 4: Đấu nối vào các Controller (Gỡ bỏ DemoAlgorithmAdapter)
- **Mục tiêu:** Thay thế stub `DemoAlgorithmAdapter` trong `GraphController` và `CpuController` bằng `SocketAlgorithmClient`, bọc tác vụ trong JavaFX `Task`.
- **File cần sửa:**
  - `GraphController.java`: Sửa thuộc tính `algorithmClient = new SocketAlgorithmClient()`. Sửa method `handleRun()` dùng `new Thread(new Task<GraphResponse>() { ... }).start()`.
  - `CpuController.java`: Sửa method `handleRun()` tương tự để cập nhật bảng và Gantt qua `Platform.runLater()`.
- **Phụ thuộc:** Bước 3.
- **Tiêu chí hoàn thành:** Mở app, nhấn "Gửi yêu cầu" ở màn hình Graph và CPU, thấy dữ liệu trên UI thay đổi đúng theo kết quả tính toán do Server trả về; UI vẫn mượt mà, không bị lag.

### Bước 5: Hoàn thiện tính năng Quản lý tài khoản & Heartbeat
- **Mục tiêu:** Chuyển xác thực tài khoản và kiểm tra trạng thái Server về backend.
- **File cần tạo/sửa:**
  - `MainController.java`: Thêm `ScheduledExecutorService` gửi ping 5s/lần cập nhật màu `serverStatusDot` và chữ `serverStatusText`.
  - `LoginController.java` & `AuthModalController.java`: Gửi message `AUTH_LOGIN` / `AUTH_REGISTER` tới Server.
  - Phía Server: Lưu danh sách user vào file `users.json` hoặc SQLite database đơn giản.
  - `App.java`: Thêm `primaryStage.setOnCloseRequest(e -> networkClient.disconnect());` để giải phóng tài nguyên.
- **Gỡ mục Mock Registry:** #4, #5, #7, #9.
- **Tiêu chí hoàn thành:** Tắt Server -> UI đổi sang màu đỏ "Mất kết nối"; bật Server -> UI tự động xanh "Đã kết nối". Đăng ký tài khoản trên máy A, đăng nhập được trên máy B.

---

## 10. Conventions & Lưu ý cho AI tiếp theo

1. **Bảo tồn toàn bộ hệ thống giao diện (UI & CSS):**
   - Không được thay thế JavaFX bằng Swing hoặc Web/React.
   - Giữ nguyên các class token CSS (`.card`, `.btn`, `.btn-primary`, `.badge`, `.result-box`) trong `app.css`. UI hiện tại đã được chau chuốt rất kỹ theo phong cách hiện đại.
2. **Quy ước điều hướng Scene:**
   - App sử dụng cơ chế `BorderPane` trong `main.fxml`, vùng trung tâm là `contentArea` (`StackPane`).
   - Việc chuyển view thực hiện qua `AppState.getInstance().navigateTo("viewName")`. Không được tạo thêm `Stage` mới bừa bãi ngoài `App.showLoginView()` và `App.showMainView()`.
3. **Quy tắc luồng JavaFX (BẮT BUỘC):**
   - Mọi thao tác I/O (đọc/ghi Socket, sleep, chờ phản hồi mạng) **PHẢI** nằm trong Thread riêng hoặc `javafx.concurrent.Task`.
   - Mọi thao tác cập nhật thuộc tính Node giao diện (`setText`, `setItems`, `renderGraph`, `renderGantt`, `showAlert`) **BẮT BUỘC** phải nằm trong `Platform.runLater(() -> { ... })`.
4. **Quy chuẩn mã lỗi và ngoại lệ:**
   - Khi mất kết nối hoặc server từ chối, client cần hiển thị `Alert(AlertType.ERROR)` thân thiện thay vì in stack trace ra console hay làm crash app.

---

## 11. Phụ lục: Code cốt lõi

### 11.1. Service Interface & Mock Adapter hiện tại

#### `src/main/java/com/algorithmstudio/service/AlgorithmClient.java`
```java
package com.algorithmstudio.service;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;

public interface AlgorithmClient {
    GraphResponse solveShortestPath(GraphRequest request) throws Exception;
    CpuResponse scheduleCpu(CpuRequest request) throws Exception;
}
```

#### `src/main/java/com/algorithmstudio/service/DemoAlgorithmAdapter.java` (Trích đoạn xử lý Mock)
```java
package com.algorithmstudio.service;

import com.algorithmstudio.model.*;
import java.util.*;

public class DemoAlgorithmAdapter implements AlgorithmClient {

    @Override
    public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
        // TODO: SOCKET_INTEGRATION - Send GraphRequest over Java Socket to Server here.
        if (request.getNodes() == null || request.getNodes().size() < 10) {
            throw new IllegalArgumentException("Đồ thị phải có tối thiểu 10 đỉnh.");
        }
        
        List<String> path;
        int totalCost;
        if ("A".equals(request.getSource()) && "L".equals(request.getDestination())) {
            path = List.of("A", "C", "E", "F", "H", "I", "J", "L");
            totalCost = 16;
        } else {
            path = List.of(request.getSource(), request.getDestination());
            totalCost = 0;
        }

        return new GraphResponse(
                request.getAlgorithm(),
                new ArrayList<>(request.getNodes()),
                new ArrayList<>(request.getEdges()),
                request.getSource(),
                request.getDestination(),
                path,
                totalCost
        );
    }

    @Override
    public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
        // TODO: SOCKET_INTEGRATION - Send CpuRequest over Java Socket to Server here.
        List<ProcessTask> processes = request.getProcesses();
        int quantum = request.getQuantum();

        if ("RR".equalsIgnoreCase(request.getAlgorithm()) && processes.size() == 6 && quantum == 3) {
            List<GanttSegment> segments = List.of(
                    new GanttSegment("P1", 0, 3), new GanttSegment("P2", 3, 6),
                    new GanttSegment("P3", 6, 9), new GanttSegment("P4", 9, 11),
                    new GanttSegment("P1", 11, 13), new GanttSegment("P5", 13, 16),
                    new GanttSegment("P6", 16, 19), new GanttSegment("P3", 19, 22),
                    new GanttSegment("P5", 22, 24), new GanttSegment("P6", 24, 25)
            );
            List<ProcessMetric> metrics = List.of(
                    new ProcessMetric("P1", 0, 5, 2, 13, 8),
                    new ProcessMetric("P2", 1, 3, 1, 6, 2),
                    new ProcessMetric("P3", 2, 6, 4, 22, 14),
                    new ProcessMetric("P4", 3, 2, 3, 11, 6),
                    new ProcessMetric("P5", 5, 4, 2, 24, 15),
                    new ProcessMetric("P6", 6, 5, 1, 25, 14)
            );
            return new CpuResponse("Round Robin", 3, segments, metrics, 6.8, 17.7, 0.24, 25);
        }
        // ... (mô phỏng fallback FCFS)
    }
}
```

### 11.2. Controller tiêu biểu: `GraphController.java` (Điểm nghẽn luồng)
```java
    private void handleRun() {
        btnGraphRun.setDisable(true);
        btnGraphRun.setText("Đang xử lý…");

        // CHÚ Ý: Platform.runLater KHÔNG tạo luồng mới mà chạy trên UI thread!
        // Cần thay bằng Task/Thread nền khi kết nối Socket.
        Platform.runLater(() -> {
            try {
                GraphRequest req = parsePayload();
                GraphResponse res = algorithmClient.solveShortestPath(req);
                applyResponse(res);
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu", ex.getMessage());
            } finally {
                btnGraphRun.setDisable(false);
                btnGraphRun.setText("Gửi yêu cầu");
                btnGraphRun.setGraphic(IconHelper.createIcon("send", 14, "icon-white"));
            }
        });
    }
```

### 11.3. Cấu hình Maven: `pom.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>com.algorithmstudio</groupId>
    <artifactId>algo-visual</artifactId>
    <version>1.0.0</version>
    <packaging>jar</packaging>

    <name>AlgoVisual - Algorithm Studio</name>
    <description>Visual Analytics Desktop Application for Shortest Path and CPU Scheduling</description>

    <properties>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
        <javafx.version>17.0.12</javafx.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.openjfx</groupId>
            <artifactId>javafx-controls</artifactId>
            <version>${javafx.version}</version>
        </dependency>
        <dependency>
            <groupId>org.openjfx</groupId>
            <artifactId>javafx-fxml</artifactId>
            <version>${javafx.version}</version>
        </dependency>
        <dependency>
            <groupId>org.openjfx</groupId>
            <artifactId>javafx-graphics</artifactId>
            <version>${javafx.version}</version>
        </dependency>
        <dependency>
            <groupId>org.openjfx</groupId>
            <artifactId>javafx-swing</artifactId>
            <version>${javafx.version}</version>
        </dependency>
        <dependency>
            <groupId>com.google.code.gson</groupId>
            <artifactId>gson</artifactId>
            <version>2.10.1</version>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.11.0</version>
                <configuration>
                    <source>17</source>
                    <target>17</target>
                    <encoding>UTF-8</encoding>
                </configuration>
            </plugin>
            <plugin>
                <groupId>org.openjfx</groupId>
                <artifactId>javafx-maven-plugin</artifactId>
                <version>0.0.8</version>
                <executions>
                    <execution>
                        <id>default-cli</id>
                        <configuration>
                            <mainClass>com.algorithmstudio.App</mainClass>
                        </configuration>
                    </execution>
                </executions>
            </plugin>
        </plugins>
    </build>
</project>
```
