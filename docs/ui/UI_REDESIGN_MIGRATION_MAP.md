# UI REDESIGN MIGRATION MAP — ALGORITHM STUDIO
**Dự án:** AlgoVisual / Algorithm Studio (Lập trình Ứng dụng Mạng)  
**Tác giả:** Senior JavaFX UI Architect  
**Căn cứ kỹ thuật:** *Đặc tả kỹ thuật UI/UX JavaFX — Bản phản biện & hoàn thiện (v2)* và *UI Architecture Audit Baseline (`UI_AUDIT_BASELINE.md`)*  
**Trạng thái:** Kế hoạch thực thi (Migration Blueprint)  
**Ngày lập:** 2026-10-02  

---

## 1. NGUYÊN TẮC THIẾT KẾ & KHÓA RÀNG BUỘC (DESIGN GUARDRAILS)

Trước khi thực thi bất kỳ task nào trong chuỗi redesign, toàn bộ đội ngũ kỹ thuật phải tuân thủ 6 nguyên tắc bất biến:

1. **Clarity (Rõ ràng):** Mỗi màn hình chỉ có đúng một mục đích chính và tối đa **một primary action** nổi bật.
2. **Deference (Tôn trọng nội dung):** Chrome (thanh điều hướng, viền, icon) lùi lại; dữ liệu trực quan (đồ thị, Gantt, bảng) là trung tâm thị giác.
3. **Depth (Chiều sâu tự nhiên):** Phân tầng bằng độ sáng nền (`base` < `surface` < `raised`) và separator 1px mảnh (`-color-border`), không dùng viền dày hay gradient.
4. **Consistency (Nhất quán):** Mọi kích thước, khoảng cách, màu sắc, bo góc đều phải ánh xạ qua **Design Token**. Tuyệt đối không hard-code px hoặc mã hex tự do.
5. **Softness & Balance (Cân đối & mềm mại qua Soft Profile):** Bo góc đồng tâm theo công thức $R_{con} = R_{cha} - P_{đệm}$; ngăn cách bằng khoảng trắng và chênh nền thay vì kẻ khung dày; căn chỉnh quang học icon và chữ.
6. **Reuse First (Ưu tiên tái sử dụng):** Chuẩn JavaFX control -> Composition -> CellFactory/Skin -> Custom control (chỉ khi có ADR).

### Danh sách điều CẤM TUYỆT ĐỐI (Zero Tolerance)
- ❌ Không "macOS cosplay" (không thanh menu giả, không title bar giả dạng Mac).
- ❌ Không fake traffic lights (không nút tròn đỏ/vàng/xanh trang trí).
- ❌ Không dùng blur / vibrancy / glassmorphism (tốn GPU Prism, không ổn định trên Windows).
- ❌ Không dùng linear-gradient trang trí trên button/card.
- ❌ Không card-inside-card-inside-card (chống lồng ghép quá 2 cấp surface).
- ❌ Không thêm shadow cho control thường (Button/TextField/Card phẳng); shadow chỉ dành cho lớp nổi (Popup/Modal/Menu).
- ❌ Không gán `cursor: hand` cho toàn bộ button/card (tuân thủ desktop HIG: giữ cursor mặc định, chỉ link và split divider mới đổi cursor).
- ❌ Không thêm inline CSS mới (`style="..."`).
- ❌ Không hard-code `layoutX` / `layoutY` mới cho nội dung chính.
- ❌ Không đổi DTO, không sửa `AlgorithmClient` / `DemoAlgorithmAdapter`, không đổi behavior thuật toán.
- ❌ Không thêm dependency mới (ControlsFX, MaterialFX, Ikonli...) vào `pom.xml`.

---

## 2. DESIGN SYSTEM & TOKEN FOUNDATION PROPOSAL (CHO TASK UI-01)

Đề xuất kiến trúc CSS 5 tầng mới thay thế `app.css` cồng kềnh 869 dòng:

```
src/main/resources/com/algorithmstudio/css/
├── theme.css           # Tokens gốc, dark mode mặc định, typography, reset focus Modena
├── theme-light.css     # Ghi đè tokens khi kích hoạt class .theme-light
├── theme-dark.css      # Tokens dark mode chuẩn hóa
├── components.css      # Thư viện component: button, segmented, input, table, badge, modal
└── layout.css          # Shell layout: sidebar, topbar, inset workspace, status bar
```

### 2.1. Thang Spacing Grid (Lưới 4pt)
| Token | Giá trị px | Ứng dụng |
|---|---|---|
| `space-xs` | 4px | Khoảng cách icon nhỏ, padding cực gọn |
| `space-sm` | 8px | Khoảng cách giữa các nút toolbar, icon gap, gap dòng bảng |
| `space-md-compact` | 12px | Padding card compact, khoảng cách giữa các field form |
| `space-md` | 16px | Padding card standard, khoảng cách giữa các section con |
| `space-lg` | 24px | Khoảng cách giữa các khối lớn, padding ngoài của page |
| `space-xl` | 32px | Khoảng cách Hero section, padding landing workspace |

### 2.2. Density & Kích thước Control
| Control Type | Compact Mode | Standard Mode (Mặc định) |
|---|---|---|
| Chiều cao Button / TextField / ComboBox | 28px | **32px** |
| Chiều cao hàng Bảng (`fixedCellSize`) | 28px | **32px** (thay cho 36px hiện tại) |
| Padding Card | 12px | **16px** (thay cho 20px) |
| Icon Size | 14px | **16px** (trong khung 28×28) |

### 2.3. Typography Hierarchy
- **Font Stack:** `"Inter", "Segoe UI", "SF Pro Text", "Helvetica Neue", sans-serif;`
- **Monospace Stack:** `"JetBrains Mono", "Consolas", monospace;` (dành cho JSON, ID, số đo)

| Cấp bậc | Cỡ chữ / Weight | Token màu chữ | Ứng dụng |
|---|---|---|---|
| **Title (H1)** | 20px / Bold | `-color-fg-strong` | Tiêu đề chính màn hình (thay thế cỡ 28px quá khổ) |
| **Section (H2/H3)** | 14px / SemiBold | `-color-fg-strong` | Tiêu đề Card, tiêu đề nhóm tham số |
| **Body** | 13px / Regular | `-color-fg-default` | Văn bản nội dung, nhãn form, ô nhập liệu |
| **Caption** | 12px / Regular | `-color-fg-muted` | Ghi chú, giải thích, đơn vị đo (không dùng 10px-11px) |

### 2.4. Thang Radius (Soft Profile Token)
| Token | Giá trị px | Đối tượng áp dụng |
|---|---|---|
| `r-xs` | 4px | Checkbox, thanh cuộn (`thumb`), sub-tag |
| `r-sm` | 6px | Control compact, dòng TableView được chọn (`-fx-background-insets: 1 8;`) |
| `r-md` | 8px | Button standard, TextField, ComboBox, Segmented outer |
| `r-lg` | 12px | Card nội dung, Popup menu, Inset workspace container |
| `r-xl` | 16px | Dialog, Modal card (Auth, Update, API modal) |
| `r-full` | 999px (Pill) | Status Badge, Chip đường đi, Segmented thumb |

### 2.5. Tonal Hierarchy & Palette Tokens

```css
.root {
    /* Tonal Background Hierarchy */
    -color-bg-base: #1E1E1E;        /* Vùng làm việc chính (~60% diện tích) */
    -color-bg-surface: #252526;     /* Sidebar, topbar, status bar (~30%) */
    -color-bg-raised: #2D2D30;      /* Card, modal, popup menu */
    -color-border: #3C3C3C;         /* Viền mỏng 1px ngăn cách */

    /* Typography Colors */
    -color-fg-default: #D4D4D4;     /* Chữ thường, body */
    -color-fg-strong: #FFFFFF;      /* Tiêu đề H1/H2/H3 */
    -color-fg-muted: #9DA0A6;       /* Caption, placeholder (đạt WCAG >= 5.5:1) */

    /* Interactive Accent (Ngân sách <= 10%) */
    -color-accent-fill: #0E639C;    /* Nền primary button, tab active */
    -color-accent-fg: #3794FF;      /* Link, icon active, text nhấn */
    -color-focus: #007FD4;          /* Focus ring */

    /* Status Colors */
    -color-danger: #F48771;
    -color-success: #89D185;
    -color-warning: #CCA700;

    /* Reset Modena Focus */
    -fx-focus-color: transparent;
    -fx-faint-focus-color: transparent;
}

/* Light Mode Overrides */
.root.theme-light {
    -color-bg-base: #FFFFFF;
    -color-bg-surface: #F3F3F3;
    -color-bg-raised: #FFFFFF;
    -color-border: #E0E0E0;

    -color-fg-default: #1F1F1F;
    -color-fg-strong: #000000;
    -color-fg-muted: #616161;

    -color-accent-fill: #005FB8;
    -color-accent-fg: #005FB8;
    -color-focus: #005FB8;

    -color-danger: #C72E0F;
    -color-success: #1A7F37;
    -color-warning: #946800;
}
```

---

## 3. REDESIGN MIGRATION MATRIX (11 MÀN HÌNH)

Phân loại 3 mức độ tái cấu trúc:
- **KEEP STRUCTURE:** Giữ nguyên khung bố cục FXML, chỉ thay đổi CSS class ngữ nghĩa, loại bỏ inline style và chuẩn hóa spacing/tokens.
- **PARTIAL RESTRUCTURE:** Giữ nguyên các container cốt lõi và bindings fx:id, nhưng sắp xếp lại phân bố khoảng trắng, chỉnh sửa percentWidth trong GridPane, hoặc nắn chỉnh hierarchy thẻ.
- **FULL VISUAL RESTRUCTURE:** Viết lại cấu trúc FXML mới để xóa bỏ card lồng card, gỡ bỏ nested ScrollPane, chuyển sang bố cục Inset đồng tâm đạt chuẩn Apple HIG.

### 3.1. Ma trận phân loại tổng thể

| Màn hình | Phân loại | Mục tiêu UX chính | Rủi ro kỹ thuật | Task thực hiện |
|---|---|---|---|---|
| **Main Shell** | **PARTIAL RESTRUCTURE** | Chuyển sidebar sang Inset Soft Profile, tự co giãn khi width < 1024px, chuẩn hóa Topbar | Cao (quản lý 24 bindings, modal backdrop, scene swap) | UI-03 |
| **Login Standalone** | **PARTIAL RESTRUCTURE** | Loại bỏ 10 inline styles, đồng tâm hóa form card 16px, căn chỉnh optical balance | Trung bình (16 bindings, chuyển cảnh App.showMainView) | UI-04 |
| **Auth Modal** | **PARTIAL RESTRUCTURE** | Đồng bộ visual hoàn toàn với Login Standalone, chuẩn hóa elevation modal | Trung bình (17 bindings, backdrop click handler) | UI-04 |
| **Landing** | **KEEP STRUCTURE** | Giữ cơ chế responsive scale ảnh, đưa DropShadow vào CSS, padding chuẩn 24px | Thấp (2 bindings) | UI-05 |
| **Overview** | **PARTIAL RESTRUCTURE** | Thu gọn typography Hero (28px -> 20px), cân đối 2 thẻ module, chuẩn hóa chip | Thấp (9 bindings, chỉ điều hướng tĩnh) | UI-05 |
| **Graph Workspace** | **FULL VISUAL RESTRUCTURE** | Tách vùng Canvas thành Work Surface chính; gộp tham số & upload thành thanh bên gọn gàng; loại bỏ ScrollPane ngoài ép kích thước | **RẤT CAO** (20 bindings, custom GraphCanvas, FileChooser, JSON parsing) | UI-06 |
| **CPU Workspace** | **FULL VISUAL RESTRUCTURE** | Đưa Gantt Chart và TableView thành 2 vùng trọng tâm; thanh tham số thu gọn phía trên; Gantt hỗ trợ cuộn ngang nếu nhiều process | **RẤT CAO** (24 bindings, GanttChartPane, TableColumn factories, CSV export) | UI-07 |
| **Datasets** | **KEEP STRUCTURE** | Chuẩn hóa danh sách dataset item theo style row chuẩn, bỏ shadow thừa | Thấp (8 bindings) | UI-08 |
| **Account Center** | **PARTIAL RESTRUCTURE** | Tinh gọn 3 action card thành danh sách thao tác chuẩn, avatar đồng tâm | Trung bình (24 bindings, sync AppState user data) | UI-09 |
| **Update Modal** | **KEEP STRUCTURE** | Gỡ bỏ inline styles, chuẩn hóa grid 12px, nút Lưu/Khôi phục đồng bộ | Trung bình (10 bindings) | UI-09 |
| **API Modal** | **KEEP STRUCTURE** | Đưa TextArea sang Consolas/JetBrains Mono chuẩn, đóng popup nhẹ nhàng | Thấp (4 bindings) | UI-09 |

---

### 3.2. Đặc tả chi tiết từng màn hình

#### 1. Main Shell (`main.fxml`)
- **Phân loại:** `PARTIAL RESTRUCTURE`
- **Mục tiêu UX:** Tạo cảm giác một Workstation thanh thoát; thanh bên sidebar lùi lại nền `surface`; vùng làm việc trung tâm là card lớn `r-lg` (Inset) nền `base`.
- **Thành phần giữ nguyên:**
  - Toàn bộ danh sách 6 nút điều hướng (`btnNavLanding` ... `btnNavAccount`).
  - Hộp thông tin tài khoản thu nhỏ (`accountTrigger`) và ContextMenu.
  - Vị trí `modalOverlay` và `modalCardContainer`.
- **Thành phần sẽ đổi:**
  - Thay thế màu viền cứng của sidebar bằng chênh lệch nền hoặc separator 1px `rgba(255,255,255,0.08)`.
  - Thay đổi kích thước chiều cao Topbar thành 48px gọn gàng.
  - Gỡ bỏ hoàn toàn inline style trên `serverStatusBox` và `breadcrumbCurrent`.
- **Controller Contract bảo vệ:** Toàn bộ 24 `fx:id` trong bảng contract map của `MainController`.
- **CSS Migration Dependency:** `layout.css`, `theme.css`.
- **Rủi ro:** Khi collapse sidebar, code Java `toggleSidebar()` đang can thiệp trực tiếp vào `prefWidth`. Cần đảm bảo CSS không xung đột với Java property binding.

#### 2. Login Standalone (`login.fxml`) & Auth Modal (`auth_modal.fxml`)
- **Phân loại:** `PARTIAL RESTRUCTURE`
- **Mục tiêu UX:** Giao diện đăng nhập tập trung, không phân tâm; thẻ form bo góc `r-xl` (16px) với elevation rõ ràng; ô nhập liệu đạt chiều cao Standard 32px; focus ring mềm mại.
- **Thành phần giữ nguyên:**
  - Bộ 2 tab Đăng nhập / Đăng ký (`tabLogin`, `tabRegister`).
  - Các trường dữ liệu tài khoản (`loginUsername`, `loginPassword`, `regUsername`, `regPassword`, `regFullName`, `regGender`, `regDob`).
  - Nút submit và logic xác thực trong `LoginController` / `AuthModalController`.
- **Thành phần sẽ đổi:**
  - Xóa 100% inline styles trong FXML: `-fx-background-color`, `-fx-padding`, `-fx-font-size`, `-fx-font-weight`.
  - Thay thông báo lỗi `msgLogin` / `msgRegister` từ việc can thiệp inline style trong Java sang sử dụng style class `.error-label` / `.success-label`.
- **Controller Contract bảo vệ:** 16 `fx:id` (`LoginController`) và 17 `fx:id` (`AuthModalController`).
- **CSS Migration Dependency:** `components.css`.

#### 3. Landing (`landing.fxml`) & Overview (`overview.fxml`)
- **Phân loại:**
  - Landing: `KEEP STRUCTURE`
  - Overview: `PARTIAL RESTRUCTURE`
- **Mục tiêu UX:**
  - Landing: Hiển thị tác phẩm nghệ thuật đồ thị cân đối quang học, viền mềm, không cắt hình khi co giãn.
  - Overview: Dashboard cấp cao, giảm kích thước H1 từ 28px xuống 20px để tránh lấn át nội dung; các thẻ bài toán (Graph, CPU) đối xứng quang học hoàn hảo.
- **Thành phần giữ nguyên:**
  - 3 metric top trên Overview.
  - 2 card bài toán Đồ thị và CPU cùng nút "Mở trình trực quan".
- **Thành phần sẽ đổi:**
  - Loại bỏ các class chết `landing-lead-card`, `landing-step-card` trong CSS.
  - Chuyển `DropShadow` của Landing từ code sang style class hoặc giữ hiệu ứng mềm đơn lớp.
- **Controller Contract bảo vệ:** `rootContainer`, `heroImageView` (Landing); 9 `fx:id` (Overview).

#### 4. Graph Workspace (`graph.fxml`)
- **Phân loại:** `FULL VISUAL RESTRUCTURE`
- **Mục tiêu UX:** Đây là màn hình quan trọng nhất của đồ án mạng:
  - Hiện tại: Vùng nhập dữ liệu (Card 1) và vùng Canvas (Card 2) xếp chồng dọc, người dùng phải cuộn chuột liên tục để thấy kết quả. ScrollPane ngoài lồng ScrollPane trong gây trải nghiệm kém.
  - Mục tiêu mới: Tái cấu trúc thành **Split Workspace** hoặc bố cục 2 cột cân đối: Cột trái (380px) chứa tham số, upload file, JSON payload; Cột phải (Vgrow ALWAYS) chứa `GraphCanvas` mở rộng tối đa màn hình. Người dùng bấm "Gửi yêu cầu" sẽ thấy ngay đường đi ngắn nhất sáng lên mà không cần cuộn!
- **Thành phần giữ nguyên:**
  - Custom component `GraphCanvas` và toàn bộ logic vẽ `renderGraph()`.
  - Toàn bộ trường input, dropzone, combobox và buttons.
  - Nút "Xuất PNG" và logic chụp ảnh `captureImage()`.
- **Thành phần sẽ đổi:**
  - Xóa bỏ việc bọc ScrollPane cứng 1180×620 quanh canvas. Cho phép Canvas co giãn hoặc pan mượt mà.
  - Dọn dẹp 2 biến thừa `legendSwatchDefault`, `legendSwatchPath` trong `GraphController` (xác nhận an toàn).
- **Controller Contract bảo vệ:** Toàn bộ 20 `fx:id` đọc/ghi của `GraphController`.
- **Rủi ro:** `GraphCanvas` sử dụng tọa độ cứng `NODE_POSITIONS` (trên khung 1180×620). Khi bố cục lại, cần đảm bảo Canvas không bị cắt đỉnh L hoặc A.

#### 5. CPU Scheduling Workspace (`cpu.fxml`)
- **Phân loại:** `FULL VISUAL RESTRUCTURE`
- **Mục tiêu UX:**
  - Hiện tại: 3 Card xếp dọc (Dữ liệu -> Gantt -> Bảng kết quả) khiến trang bị kéo rất dài.
  - Mục tiêu mới: Bố cục trực quan hóa phân tầng: Nhóm điều khiển thuật toán gọn gàng ở đỉnh -> Giản đồ Gantt nổi bật ở trung tâm -> Bảng phân tích chi tiết tiến trình (TableView) tận dụng phần đáy với chiều cao hàng 32px chuẩn mực.
- **Thành phần giữ nguyên:**
  - Custom component `GanttChartPane` và logic render timeline.
  - ToggleGroup 4 thuật toán CPU (FCFS, SJF, Priority, Round Robin).
  - TableView với 6 TableColumn.
  - Logic tính toán và hàm `handleExportCsv()`.
- **Thành phần sẽ đổi:**
  - Thay màu sắc cứng các khối Gantt (`gantt-block-*`) bằng các biến semantic token.
  - Sửa `fixedCellSize="36"` thành `32px` chuẩn.
  - Gán `VBox.vgrow="ALWAYS"` cho TableView để co giãn theo chiều cao cửa sổ.
- **Controller Contract bảo vệ:** Toàn bộ 24 `fx:id` trong `CpuController`.

#### 6. Datasets (`datasets.fxml`) & Account (`account.fxml`)
- **Phân loại:**
  - Datasets: `KEEP STRUCTURE`
  - Account: `PARTIAL RESTRUCTURE`
- **Mục tiêu UX:**
  - Datasets: Danh sách các bộ dữ liệu sẵn có trình bày dạng danh sách phẳng, bo góc `r-md`, phân biệt rõ dataset đồ thị và CPU.
  - Account: Hồ sơ cá nhân với avatar đồng tâm; các thẻ thao tác (Cập nhật, Đăng xuất) trình bày mạch lạc, không lồng card trong card.
- **Thành phần giữ nguyên:**
  - Toàn bộ các nút điều hướng và lắng nghe sự kiện người dùng trong `AccountController`.
- **Controller Contract bảo vệ:** 8 `fx:id` (`DatasetsController`) và 24 `fx:id` (`AccountController`).

#### 7. Update Modal (`update_modal.fxml`) & API Modal (`api_modal.fxml`)
- **Phân loại:** `KEEP STRUCTURE`
- **Mục tiêu UX:** Hộp thoại nổi có kích thước cân đối, viền `r-xl` (16px), một lớp shadow rộng-nhẹ `dropshadow(gaussian, rgba(0,0,0,0.20), 24, 0, 0, 8)`.
- **Thành phần giữ nguyên:** Toàn bộ form nhập liệu, TextArea hợp đồng và nút Lưu/Hủy.
- **Controller Contract bảo vệ:** 10 `fx:id` (`UpdateModalController`) và 4 `fx:id` (`ApiModalController`).

---

## 4. LỘ TRÌNH THỰC THI TOÀN DIỆN (UI-01 ĐẾN UI-13)

Để đảm bảo không bao giờ làm gãy ứng dụng và kiểm soát được tiến độ, toàn bộ quá trình redesign được chia thành 13 chặng tuần tự:

```mermaid
graph TD
    UI00[UI-00: Audit Baseline] --> UI01[UI-01: Design Foundation]
    UI01 --> UI02[UI-02: Component System]
    UI02 --> UI03[UI-03: Main Shell & Nav]
    UI03 --> UI04[UI-04: Login & Auth Modal]
    UI04 --> UI05[UI-05: Landing & Overview]
    UI05 --> UI06[UI-06: Graph Workspace]
    UI06 --> UI07[UI-07: CPU Workspace]
    UI07 --> UI08[UI-08: Datasets Center]
    UI08 --> UI09[UI-09: Account & Dialogs]
    UI09 --> UI10[UI-10: Responsive & HiDPI]
    UI10 --> UI11[UI-11: Accessibility & Shortcuts]
    UI11 --> UI12[UI-12: Visual QA & Comparison]
    UI12 --> UI13[UI-13: Code Cleanup & Delivery]
```

### Chi tiết từng giai đoạn:

- **UI-00 — UI Architecture Audit & Redesign Baseline (HIỆN TẠI):**
  - Khảo sát 11 FXML, 11 Controller, CSS hiện tại.
  - Lập Controller Contract Map, xác định rủi ro.
  - Chụp 10 baseline screenshots.
  - Build verification PASS.

- **UI-01 — Design Foundation & Token Architecture:**
  - Xây dựng 5 file CSS kiến trúc mới: `theme.css`, `theme-light.css`, `theme-dark.css`, `components.css`, `layout.css`.
  - Tích hợp thang spacing 4pt, font stack Inter, radius Soft Profile, color tokens.
  - Cập nhật `ThemeManager.java` nạp đúng kiến trúc CSS mới mà không làm gãy giao diện hiện tại.

- **UI-02 — Core Component System:**
  - Hoàn thiện styles cho Button (primary, secondary, tertiary, icon-btn) với đủ 5 trạng thái (`default`, `:hover`, `:pressed`, `:focused`, `:disabled`).
  - Hoàn thiện Segmented Control, Input Fields (TextField, ComboBox, TextArea, DatePicker).
  - Hoàn thiện TableView, Badges, Chips và Card containers.

- **UI-03 — Main Shell & Window Navigation:**
  - Refactor `main.fxml`: Sidebar Inset, Activity Bar collapse mượt mà, Topbar 48px.
  - Đồng bộ logic `MainController` và ContextMenu tài khoản.

- **UI-04 — Login & Auth Modal:**
  - Refactor `login.fxml` và `auth_modal.fxml`.
  - Loại bỏ hoàn toàn inline styles, áp dụng token chuẩn, focus ring đồng tâm.

- **UI-05 — Landing & Overview Dashboard:**
  - Refactor `landing.fxml` và `overview.fxml`.
  - Tinh chỉnh typography Hero, sắp xếp đối xứng quang học các card module.

- **UI-06 — Graph Visualization Workspace:**
  - Tái cấu trúc `graph.fxml`: đưa `GraphCanvas` thành trung tâm thị giác.
  - Token hóa màu sắc đỉnh, cạnh, đường đi trong `GraphCanvas.java` và CSS.
  - Bảo vệ 100% logic thuật toán `parsePayload` và `solveShortestPath`.

- **UI-07 — CPU Scheduling Workspace:**
  - Tái cấu trúc `cpu.fxml`: phân tầng tham số -> Gantt Chart -> Bảng kết quả.
  - Token hóa dải màu `GanttChartPane.java`.
  - Tối ưu bảng tiến trình `TableView` co giãn tự nhiên.

- **UI-08 — Datasets Center:**
  - Refactor `datasets.fxml`.
  - Chuẩn hóa các dòng dataset item, icon và nút thao tác.

- **UI-09 — Account Center & Modals:**
  - Refactor `account.fxml`, `update_modal.fxml`, `api_modal.fxml`.
  - Chuẩn hóa layout hồ sơ, loại bỏ card lồng card.

- **UI-10 — Responsive Layout & HiDPI Optimization:**
  - Kiểm thử và tinh chỉnh layout trên các độ phân giải từ 960×600 đến 1920×1080.
  - Tự động co gọn Sidebar thành Icon Bar khi màn hình hẹp.

- **UI-11 — Keyboard Navigation & Accessibility:**
  - Đảm bảo phím tắt hoạt động: Enter để submit, ESC để đóng modal, Ctrl+B toggle sidebar.
  - Thiết lập Tab order hợp lý trên form.
  - Kiểm tra độ tương phản WCAG 2.2 AA (≥ 4.5:1 cho text).

- **UI-12 — Visual QA & Regression Verification:**
  - Chụp bộ ảnh màn hình mới sau redesign.
  - So sánh trực quan đối ứng với 10 ảnh baseline chụp ở task UI-00 để chứng minh sự lột xác hoàn hảo.

- **UI-13 — Dead Code Cleanup & Final Handover:**
  - Xóa bỏ các selector CSS mồ côi (dead code) đã được nhận diện trong UI-00.
  - Dọn dẹp các field FXML không dùng (`legendSwatch*`).
  - Đóng gói tài liệu bàn giao kỹ thuật cuối cùng.

---

## 5. KẾ HOẠCH BẢO VỆ TOÀN VẸN LOGIC HỆ THỐNG (SAFETY NET)

1. **Không sửa đổi Data Models:** Tuyệt đối không thay đổi bất kỳ thuộc tính nào trong các class model: `CpuRequest`, `CpuResponse`, `GanttSegment`, `GraphRequest`, `GraphResponse`, `ProcessMetric`, `ProcessTask`, `User`.
2. **Không sửa đổi Service / Adapter:** Giữ nguyên giao diện `AlgorithmClient` và lớp giả lập `DemoAlgorithmAdapter`.
3. **Bảo toàn fx:id:** Mọi thay đổi trong FXML chỉ tác động vào bố cục container (`VBox`, `HBox`, `GridPane`) và class CSS (`styleClass`). Giữ nguyên 100% các `fx:id` đã được đánh dấu HIGH / MEDIUM trong bảng Contract Map.
4. **Kiểm tra biên dịch sau mỗi bước:** Bắt buộc chạy `.\mvn.cmd clean compile` sau mỗi task để phát hiện lỗi FXML mapping ngay lập tức.
