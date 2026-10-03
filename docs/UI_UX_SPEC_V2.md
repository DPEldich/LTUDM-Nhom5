# Đặc tả kỹ thuật UI/UX JavaFX — Bản phản biện & hoàn thiện (v2)

**Vai trò:** Senior UI Engineer, ngôn ngữ thiết kế Apple (Clarity · Deference · Depth). **Nền tảng:** JavaFX + FXML + CSS thuần (không thêm custom control). **Giả định:** ứng dụng desktop thiên về dữ liệu/workflow (bảng, form, điều hướng nhiều module). Nếu là ứng dụng hướng người dùng cuối phổ thông, mật độ (density) nên nới rộng hơn.

---

## PHẦN A — PHẢN BIỆN BẢN CỦA GEMINI

### A1. Lỗi kỹ thuật (code sẽ không chạy đúng)

| # | Gemini viết | Vấn đề | Sửa |
| --- | --- | --- | --- |
| 1 | `--space-xs`, `--space-md`… | Cú pháp CSS custom property **không tồn tại** trong JavaFX CSS. Đây là "AI slop" điển hình: lấy web CSS áp sang JavaFX. | Dùng *looked-up color* khai báo ở `.root` (`-color-bg-base: #1E1E1E;`). Với spacing, dùng style class tiện ích (`.p-sm`, `.gap-md`) hoặc hằng số trong Java; không dựa vào lookup cho số đo. |
| 2 | `text-overrun`, `wrap-text`, `pref-height` | Thiếu tiền tố. | `-fx-text-overrun`, `-fx-wrap-text`, `-fx-pref-height`. |
| 3 | Icon "kế thừa `text-fill`" với `-fx-fill` | Ikonli `FontIcon` dùng `-fx-icon-color` và `-fx-icon-size`. | `.ikonli-font-icon { -fx-icon-color: -color-fg-default; -fx-icon-size: 16; }` |
| 4 | "Tăng sáng nền 5–8%" khi hover | JavaFX CSS không có `color-mix`/`lighten`. | Dùng `derive(-color-bg-raised, 8%)` hoặc `ladder()`. |
| 5 | "Loại bỏ focus ring mờ mặc định của Modena" | Chỉ ghi đè `:focused` là chưa đủ: Modena vẽ ring qua `-fx-faint-focus-color` / `-fx-focus-color`. | Đặt hai biến này về `transparent` ở `.root`, rồi tự vẽ ring bằng `-fx-border-color` trên `:focused`. Từ JavaFX 21 có thể cân nhắc `:focus-visible` (cần kiểm tra phiên bản đang dùng) để chuột click không hiện ring. |
| 6 | `Segoe UI` làm font chính | Không có trên macOS/Linux. `Inter` không có sẵn nếu không đóng gói. | Đóng gói Inter bằng `Font.loadFont()` + fallback: `-fx-font-family: "Inter", "Segoe UI", "SF Pro Text", "Helvetica Neue", sans-serif;` |
| 7 | Token "Radius" được nhắc nhưng **không định nghĩa** | Thiếu đặc tả. | Xem B2.4. |
| 8 | Ký hiệu LaTeX `$n \times 4$`, toàn bộ tài liệu dính liền không xuống dòng | Lỗi định dạng khi copy; khó dùng làm tài liệu bàn giao. | Đã viết lại có cấu trúc. |

### A2. Lỗi thiết kế & khả năng tiếp cận

1. **Mâu thuẫn nội tại giữa "thoáng" và "IDE dày đặc".** Mục 2.1 yêu cầu tăng negative space, nhưng control cao 28px + chữ 12px là mật độ của VS Code. Không thể vừa thoáng vừa dày. → Cần **hai chế độ density** có token rõ ràng (B2.2).
2. **Tương phản màu chưa được kiểm chứng.** Thử tính nhanh theo WCAG:
   - `#858585` trên `#252526` ≈ **4.2:1** → **trượt AA** cho chữ nhỏ 11px.
   - Chữ `#007ACC` trên `#1E1E1E` ≈ **3.7:1** → trượt AA cho text (chỉ đạt 3:1 cho thành phần UI).
   - Chữ trắng trên nền `#007ACC` ≈ **4.5:1** → vừa chạm ngưỡng, không có dư địa. → Tách **accent-fill** (nền nút) và **accent-fg** (chữ/link) thành hai token (B2.1).
3. **Dùng accent cho H1 là lãng phí quỹ 10%.** Accent chỉ dành cho tương tác/trạng thái chọn; tiêu đề dùng cấp xám sáng nhất.
4. **Thiếu hệ thống độ cao (elevation) cho Dark Mode.** Gemini cấm shadow hoàn toàn nên menu, popup, dialog sẽ "dính" vào nền. Apple dùng *tonal elevation*: bề mặt càng cao càng sáng hơn một bậc; shadow nhẹ chỉ dành cho lớp nổi (popup, menu, dialog).
5. **Status Bar bị quá tải vai trò.** "Mọi trạng thái hiển thị ở Status Bar" đi ngược nguyên tắc Apple: phản hồi phải đặt **gần nơi người dùng vừa hành động**.
   - Lỗi validate → inline dưới field.
   - Tác vụ chạy nền → ProgressIndicator/`ProgressBar` ngay tại vùng liên quan + tóm tắt ở Status Bar.
   - Lỗi chặn luồng/xác nhận hành động phá hủy → dialog.
   - Status Bar chỉ chứa thông tin *môi trường* (trạng thái kết nối, số bản ghi, tiến trình tổng).
6. **"Chức năng chính ở tầm mắt thứ cấp (F-pattern)" là sai/khó hiểu.** F-pattern áp dụng cho nội dung văn bản; với app công việc, hành động chính phải **nổi bật và dự đoán được**, tối đa **một primary action mỗi màn hình/dialog**.
7. **Quy tắc "cấm mọi `extends Control/Region`" quá cứng.** Cấm tạo component dư là đúng, nhưng cấm tuyệt đối sẽ đẩy dev vào hack CSS. → Thay bằng thứ tự ưu tiên: *tái dùng → kết hợp (composition) → `CellFactory`/`Skin` → custom control chỉ khi có ADR được duyệt*.
8. **Hover cho mọi control + `cursor: hand` là thói quen web.** Trên desktop (và theo Apple HIG) con trỏ giữ mũi tên mặc định cho button/list; chỉ link văn bản và vùng kéo thả (resize divider: `H_RESIZE`) mới đổi con trỏ.
9. **Thiếu hoàn toàn các hạng mục:** Light/Dark switching, trạng thái cửa sổ không focus, chuyển động (motion), phím tắt, accessibility, tiếng Việt (dấu & line-height), empty/loading/error state, bảng dữ liệu (căn lề số), dialog/menu/tooltip, lưu trạng thái layout, HiDPI.
10. **Lưới 4pt liệt kê 7 giá trị nhưng token chỉ có 4.** Thiếu 12px và 32px — hai giá trị dùng nhiều nhất cho padding card và khoảng cách section.

---

## PHẦN B — ĐẶC TẢ HOÀN THIỆN

### B1. Nguyên tắc cốt lõi (thứ tự ưu tiên khi xung đột)

1. **Clarity** — mỗi màn hình có đúng một việc chính và một primary action.
2. **Deference** — chrome (thanh, viền, icon) lùi lại; nội dung dữ liệu là trung tâm.
3. **Depth** — phân tầng bằng độ sáng nền + 1px separator, không bằng viền dày/gradient.
4. **Consistency** — cùng một ý nghĩa → cùng một hình thức; mọi giá trị đi qua token.
5. **Softness & balance (tùy chọn qua Soft Profile, B2.6)** — bo góc theo quy tắc đồng tâm, ngăn cách bằng khoảng trắng và chênh nền thay vì đường kẻ, bố cục đối xứng quang học.
6. **Reuse first** — thứ tự: control sẵn có → composition → CellFactory/Skin → custom control (cần ADR).

Bố cục tổng thể giữ cấu trúc VS Code đã chọn vì phù hợp ứng dụng nhiều module: `BorderPane` → Left: Activity Bar (`ToggleButton` + `ToggleGroup`, dọc) + Sidebar (`SplitPane` có thể thu gọn); Center: `TabPane`; Bottom: Status Bar (`HBox`).

### B2. Design Tokens

#### B2.1. Màu (khai báo ở `.root`, Dark là mặc định, Light ghi đè bằng class `.theme-light`)

| Token | Dark | Light | Dùng cho |
| --- | --- | --- | --- |
| `-color-bg-base` | `#1E1E1E` | `#FFFFFF` | Vùng làm việc chính (≈60%) |
| `-color-bg-surface` | `#252526` | `#F3F3F3` | Sidebar, header, status bar |
| `-color-bg-raised` | `#2D2D30` | `#FFFFFF` | Card, popup, menu (kèm shadow nhẹ) |
| `-color-border` | `#3C3C3C` | `#E0E0E0` | Separator 1px |
| `-color-fg-default` | `#D4D4D4` | `#1F1F1F` | Chữ thường |
| `-color-fg-strong` | `#FFFFFF` | `#000000` | Tiêu đề |
| `-color-fg-muted` | `#9DA0A6` | `#616161` | Caption, placeholder (≥ 5.5:1 trên surface) |
| `-color-accent-fill` | `#0E639C` | `#005FB8` | Nền primary button, chọn (chữ trắng ≈ 6:1) |
| `-color-accent-fg` | `#3794FF` | `#005FB8` | Link, icon active, chữ nhấn (≈ 5.4:1) |
| `-color-focus` | `#007FD4` | `#005FB8` | Focus ring |
| `-color-danger` / `-success` / `-warning` | `#F48771` / `#89D185` / `#CCA700` | `#C72E0F` / `#1A7F37` / `#946800` | Trạng thái; **luôn đi kèm icon/nhãn**, không chỉ dựa vào màu |

Quy tắc 60-30-10 đo theo **diện tích hiển thị**: accent ≤ 10%, chỉ dùng cho: tab đang active, focus ring, primary button, selection, link. Không dùng accent làm màu trang trí.

#### B2.2. Spacing & Density (lưới 4pt, đủ bậc)

`4 · 8 · 12 · 16 · 24 · 32` (xs · sm · md-compact · md · lg · xl).

| Thuộc tính | Compact | Standard (mặc định) |
| --- | --- | --- |
| Chiều cao control (Button, TextField, ComboBox) | 28px | 32px |
| Chiều cao hàng bảng / list | 24px | 32px |
| Padding card | 12px | 16px |
| Khoảng cách giữa các field | 8px | 12–16px |

Vùng click tối thiểu **24×24px** (WCAG 2.2). Icon-button dùng khung 28×28 quanh icon 16px.

#### B2.3. Typography

- **Font:** Inter (đóng gói) → Segoe UI → SF Pro Text → sans-serif. **Monospace:** JetBrains Mono → Consolas, chỉ cho mã/ID/số cần thẳng cột.
- Đặt `-fx-font-size` ở `.root` để toàn bộ kích thước kế thừa; hỗ trợ tăng/giảm cỡ chữ toàn app.

| Cấp | Cỡ / Đậm | Màu |
| --- | --- | --- |
| Title | 20px / Bold | fg-strong |
| Section | 14px / SemiBold | fg-strong |
| Body | 13px / Regular | fg-default |
| Caption | 12px / Regular (không dùng 11px) | fg-muted |

- **Tiếng Việt:** line-height tối thiểu 1.4 để dấu không bị cắt; test chuỗi có dấu chồng ("Ử", "Ệ", "Ẫ") trên Label, Tab, TableColumn.
- Chữ có thể giãn 30–40% khi dịch ngôn ngữ: dùng `-fx-text-overrun: ellipsis` + tooltip với nội dung đầy đủ; `min-width` cho nhãn quan trọng; **không** hard-code `prefWidth` cho Label.
- Bảng: số **căn phải**, dùng font số tabular/mono; văn bản căn trái; header cột cùng căn lề với dữ liệu.

#### B2.4. Radius, viền, độ cao

- Radius: dùng thang radius của **Soft Profile** (mục B2.6). Bản "Flat IDE" gốc (0/4/6px) chỉ còn là lựa chọn khi cần mật độ tối đa.
- Viền: luôn 1px `-color-border`; không viền đôi, không viền dày.
- Elevation (tonal): `base` \< `surface` \< `raised`. Shadow chỉ cho lớp nổi: `dropshadow(gaussian, rgba(0,0,0,0.35), 12, 0, 0, 4)`; không shadow cho control thường.
- Không dùng blur/vibrancy (tốn hiệu năng Prism, kết quả không ổn định giữa nền tảng).

#### B2.5. Iconography

- Ikonli + Codicons (đồng bộ ngôn ngữ VS Code). Kích thước 16px (14px trong compact), `-fx-icon-color` theo token; icon tối giản dạng outline, không trộn nhiều bộ icon.
- Icon-only button **bắt buộc** có `Tooltip` và `setAccessibleText`.

### B2.6. Soft Profile — Apple mềm mại, bo tròn, cân đối

Đây là một **profile bật/tắt bằng class gốc** (`.root.profile-soft`), chỉ ghi đè token; không thêm component. Mục tiêu: giữ sự rõ ràng của Apple nhưng giảm cảm giác "kỹ thuật/cứng" của VS Code.

**Giới hạn cần biết trước:** JavaFX CSS không hỗ trợ *continuous corner* (squircle) như macOS/iOS, và `-fx-effect` chỉ nhận **một** shadow. Ta xấp xỉ bằng radius lớn hơn, shadow rộng-nhẹ và quan hệ đồng tâm bên dưới; không cố tái tạo squircle bằng SVG vì không co giãn được.

#### a) Thang radius (token) và quy tắc đồng tâm

| Token | Giá trị | Dùng cho |
| --- | --- | --- |
| `r-xs` | 4px | Checkbox, tag nhỏ, thanh cuộn |
| `r-sm` | 6px | Control compact, dòng được chọn trong list/table |
| `r-md` | 8px | Button, TextField, ComboBox (Standard 32px) |
| `r-lg` | 12px | Card, popup, menu, vùng làm việc dạng "inset" |
| `r-xl` | 16px | Dialog, panel nổi |
| `r-full` | cao/2 | Pill: badge, ô tìm kiếm, segmented control |

**Quy tắc đồng tâm (concentric):** `radius con = radius cha − khoảng đệm`, tối thiểu 4px. Ví dụ card 16px + padding 8px → phần tử bên trong bo 8px. Lệch quy tắc này là nguyên nhân chính khiến UI bo tròn trông "lệch/rẻ tiền".

Mỗi control phải đặt cả `-fx-background-radius` **và** `-fx-border-radius` bằng nhau, nếu không viền và nền sẽ lệch góc.

#### b) Bố cục "Inset" — cân đối và có chiều sâu mềm

- Cửa sổ nền dùng `-color-bg-surface`; vùng làm việc chính là một **card lớn `r-lg`, nền `-color-bg-base`, cách mép cửa sổ 8px** (kiểu Finder/Notes). Sidebar nằm trên nền surface, không cần viền ngăn.
- Khoảng cách giữa các khối cùng cấp **luôn bằng nhau (8px)**; padding ngang card = 1.5–2× padding dọc cho nút, bằng nhau cả bốn phía cho card.
- **Lưu ý JavaFX:** nền bo góc không cắt con. `TableView`, `ListView` bên trong card sẽ lòi góc vuông. Cách xử lý, theo thứ tự ưu tiên: (1) padding 1px quanh con và để con trong suốt; (2) một `Rectangle` làm `clip` của container, gắn bằng tiện ích tĩnh trong lớp controller, **không phải custom control**. Phải xử lý cả hai trường hợp resize.

#### c) Màu & viền mềm hơn

Profile Soft thay palette theo tông xám của Apple (bớt "đen thuần", bớt tương phản viền):

| Token | Dark | Light |
| --- | --- | --- |
| `-color-bg-surface` (cửa sổ, sidebar) | `#1C1C1E` | `#F5F5F7` |
| `-color-bg-base` (vùng làm việc) | `#2C2C2E` | `#FFFFFF` |
| `-color-bg-raised` (popup, menu) | `#3A3A3C` | `#FFFFFF` |
| `-color-separator` | `rgba(255,255,255,0.08)` | `rgba(0,0,0,0.08)` |
| `-color-accent-fill` | `#0071E3` (chữ trắng ≈ 4.7:1) | `#0071E3` |
| `-color-accent-fg` | `#4DA3FF` (≈ 6.5:1 trên surface) | `#0066CC` |

- Ưu tiên **ngăn cách bằng khoảng trắng và chênh nền** thay vì kẻ đường; `separator` chỉ dùng giữa các hàng danh sách và dưới header.
- **Không được làm mềm tới mức mất ranh giới:** viền của ô nhập liệu (TextField, ComboBox) vẫn phải đạt **≥ 3:1** với nền (WCAG 1.4.11), hoặc ô nhập có nền khác hẳn nền cha. Chỉ các đường trang trí mới được mờ.
- Tránh `#000` và `#FFF` thuần cho chữ lớn trên diện rộng; dùng `fg-strong` chỉ cho tiêu đề.

#### d) Shadow mềm (một lớp duy nhất)

- Chỉ cho lớp nổi: menu, popup, dialog, card nổi. Công thức: `dropshadow(gaussian, rgba(0,0,0,0.20), 24, 0, 0, 8)` (blur rộng, độ mờ thấp, lệch xuống).
- Dark mode: giảm shadow, tăng chênh nền (`raised` sáng hơn 1 bậc) vì shadow gần như vô hình trên nền tối.
- Không shadow cho Button/TextField/Card tĩnh.

#### e) Hình dạng control

- **Button:** `r-md`, padding `0 16px` (Standard). Primary = fill; Secondary = nền `derive(bg-base, +6%)`, **không viền**; Tertiary = chỉ chữ, hover mới hiện nền.
- **Ô tìm kiếm & badge:** pill (`r-full`).
- **Segmented control:** `ToggleButton` + `ToggleGroup`, container bo `r-md`, nút đang chọn là "viên" bo `r-sm` nổi nhẹ (đồng tâm với container, đệm 2px) — thay cho `TabPane` khi chỉ có 2–4 lựa chọn ngang hàng.
- **Dòng được chọn (Table/List):** nền bo `r-sm`, **thụt vào 4–8px hai bên** bằng `-fx-background-insets: 1 8`, thay vì tô kín cả hàng.
- **Focus ring mềm & đồng tâm:** vẽ bằng lớp nền thứ hai nhô ra 3px, radius = radius control + 3 (xem B10). Không dùng viền cứng 2px.
- **Tab:** tab đang chọn là "viên" bo `r-sm` trên nền surface, không vạch dưới chân kiểu IDE.

#### f) Cân đối quang học (optical balance)

- Icon cạnh chữ: căn theo **đường cơ sở/giữa chữ thường**, không theo khung; kiểm tra bằng mắt ở 100% và 200%, chỉnh `-fx-graphic-text-gap` 6–8px.
- Icon bo tròn (rounded caps) cho đồng bộ: ưu tiên bộ icon nét tròn; không trộn icon vuông cạnh với control bo 8px.
- Các khối đối xứng (hai card cạnh nhau, hai cột form) **cùng chiều cao hàng và cùng đường căn chữ đầu**; dùng `GridPane` với `percentWidth` thay vì `prefWidth`.
- Tiêu đề căn trái, hành động chính căn phải trong cùng một đường căn lề của card; không để nút lơ lửng giữa.
- Chuyển profile: giữ `layout` không đổi; chỉ radius, màu, shadow đổi, nên đổi qua lại không làm vỡ bố cục.

### B3. Component & State Machine

Quy tắc bố cục hàng: `[Icon 16] 8px [Label] (grow) [Trailing action]`, `alignment: CENTER_LEFT`.

| Trạng thái | Quy định (JavaFX CSS) |
| --- | --- |
| Default | Nền theo vai trò; primary = `accent-fill`, secondary = trong suốt + viền 1px, tertiary = chỉ chữ |
| `:hover` | `derive(nền, +8%)`; **giữ con trỏ mặc định** (trừ link) |
| `:focused` | Viền 1–2px `-color-focus`; không dùng ring mặc định của Modena |
| `:pressed` / `:armed` | `derive(nền, -8%)`, phản hồi tức thì |
| `:disabled` | opacity 0.4; không hover, không focus |
| Selected (Table/List) | Chọn *đang focus*: `accent-fill`; chọn khi cửa sổ/cột **mất focus**: xám trung tính (`bg-raised` sáng hơn) — chi tiết Apple hay bị bỏ sót |
| Error (field) | Viền `danger` + icon + thông báo ngắn dưới field |

Cần đặc tả thêm: ContextMenu, Tooltip (trễ 500ms), Dialog (primary action bên phải, hủy bên trái, hành động phá hủy dùng màu danger + xác nhận rõ động từ: "Xóa 3 mục", không dùng "OK").

### B4. Layout & hành vi co giãn

- Cấm `setLayoutX/Y` và `AnchorPane` tọa độ cứng cho nội dung chính; dùng `BorderPane`, `GridPane` (`ColumnConstraints` theo `percentWidth`/`hgrow`), `HBox/VBox` + `Priority.ALWAYS` có chủ đích.
- Cửa sổ: `minWidth/minHeight` được xác định (đề xuất 960×600); dưới ngưỡng này Sidebar tự thu gọn thành Activity Bar.
- `SplitPane`: thu gọn sidebar bằng phím tắt và nút; **lưu vị trí divider và tab đang mở** (`Preferences`) để khôi phục khi mở lại.
- HiDPI: kiểm tra render ở 100% / 150% / 200%; icon luôn vector.

### B5. Phản hồi hệ thống (thay thế "mọi thứ qua Status Bar")

| Tình huống | Nơi hiển thị |
| --- | --- |
| Validate form | Inline dưới field |
| Đang tải dữ liệu | Skeleton/`ProgressIndicator` ngay trong vùng đang tải |
| Danh sách rỗng | Empty state: 1 dòng giải thích + 1 hành động chính |
| Thành công không chặn | Thông báo ngắn ở Status Bar (tự ẩn sau 4s) |
| Lỗi chặn / hành động phá hủy | Dialog |
| Trạng thái môi trường (kết nối, số bản ghi, tiến trình tổng) | Status Bar |

### B6. Chuyển động

JavaFX CSS **không có transition**. Nếu cần, dùng `FadeTransition`/`Timeline` từ code: 120–200ms, ease-out; chỉ cho mở/đóng sidebar và popup. Không animation trang trí. Cung cấp tùy chọn "Giảm chuyển động" (tắt toàn bộ).

### B7. Phím tắt & Accessibility

- Mọi hành động chính có `accelerator` (Ctrl/Cmd+N, S, F, W, Ctrl/Cmd+B bật/tắt sidebar…); dùng `KeyCombination.SHORTCUT_DOWN` để tự đổi theo hệ điều hành.
- Thứ tự Tab hợp lý, thao tác hoàn toàn bằng bàn phím; `setAccessibleText/RoleDescription` cho icon-button, bảng, vùng điều hướng.
- Kiểm tra: tương phản ≥ 4.5:1 (chữ) và ≥ 3:1 (thành phần UI) cho **cả hai theme**; High Contrast của hệ điều hành không bị vỡ.

### B8. Quy tắc tái dùng component (thay cho "cấm tuyệt đối")

1. Quét `src/` trước; nếu có component tương đương → refactor tại chỗ.
2. Chưa có → ghép từ control chuẩn (composition) + `CellFactory`/`Skin`.
3. Chỉ khi 1–2 không đáp ứng → custom control, kèm ghi chú ADR (lý do, phương án đã loại).
4. Audit cuối: liệt kê toàn bộ class `extends Control/Region/Pane` (mới và cũ) và lý do tồn tại.

### B9. Bàn giao & tiêu chí nghiệm thu

**Sản phẩm**

- `theme.css` (tokens + base) + `theme-light.css` (chỉ ghi đè token) + `components.css` (class ngữ nghĩa `.btn-primary`, `.nav-item`, `.data-table`…).
- FXML: **không còn** `style="..."`, `layoutX/Y`, màu/cỡ chữ hard-code; chỉ dùng `styleClass`.
- Gọi `Application.setUserAgentStylesheet(null)` rồi nạp `Modena` + theme của ta, hoặc nạp theme trên `Scene` — thống nhất một cách trong toàn dự án.

**Checklist nghiệm thu**

- [ ] Không còn giá trị màu/khoảng cách nằm ngoài token (grep hex và `px` ngoài `theme*.css`).
- [ ] Mọi control tương tác có đủ 5 trạng thái, kiểm tra bằng bàn phím.
- [ ] Contrast đạt chuẩn ở Dark và Light.
- [ ] Đổi kích thước cửa sổ từ min → full HD không vỡ layout, không cắt dấu tiếng Việt.
- [ ] Test ở 100% / 150% / 200% scale.
- [ ] Báo cáo audit custom control (B8.4) được duyệt.
- [ ] Soft Profile: mọi radius thuộc thang `r-xs … r-full`; phần tử lồng nhau tuân theo quy tắc đồng tâm.
- [ ] Không có con vuông góc lòi ra ngoài card bo góc (kiểm tra TableView/ListView khi resize).
- [ ] Viền ô nhập liệu ≥ 3:1 dù đã làm mềm separator.

### B10. Skeleton `theme.css` (đúng cú pháp JavaFX)

```css
.root {
    -color-bg-base: #1E1E1E;
    -color-bg-surface: #252526;
    -color-bg-raised: #2D2D30;
    -color-border: #3C3C3C;
    -color-fg-default: #D4D4D4;
    -color-fg-strong: #FFFFFF;
    -color-fg-muted: #9DA0A6;
    -color-accent-fill: #0E639C;
    -color-accent-fg: #3794FF;
    -color-focus: #007FD4;

    /* tắt focus ring mặc định của Modena */
    -fx-focus-color: transparent;
    -fx-faint-focus-color: transparent;

    -fx-font-family: "Inter", "Segoe UI", "SF Pro Text", sans-serif;
    -fx-font-size: 13px;
    -fx-background-color: -color-bg-base;
    -fx-text-fill: -color-fg-default;
}

.btn-primary {
    -fx-background-color: -color-accent-fill;
    -fx-text-fill: white;
    -fx-background-radius: 4px;
    -fx-pref-height: 32px;
    -fx-padding: 0 16px;
    -fx-graphic-text-gap: 8px;
}
.btn-primary:hover   { -fx-background-color: derive(-color-accent-fill, 8%); }
.btn-primary:pressed { -fx-background-color: derive(-color-accent-fill, -8%); }
.btn-primary:focused { -fx-border-color: -color-focus; -fx-border-width: 2px; -fx-border-radius: 4px; }
.btn-primary:disabled{ -fx-opacity: 0.4; }

.ikonli-font-icon { -fx-icon-color: -color-fg-default; -fx-icon-size: 16; }
```

**Soft Profile (ghi đè token, thêm class `profile-soft` vào root):**

```css
.root.profile-soft {
    -color-bg-surface: #1C1C1E;
    -color-bg-base: #2C2C2E;
    -color-bg-raised: #3A3A3C;
    -color-separator: rgba(255,255,255,0.08);
    -color-accent-fill: #0071E3;
    -color-accent-fg: #4DA3FF;
    -color-focus-soft: rgba(77,163,255,0.45);
}

/* Vùng làm việc dạng inset, cách mép 8px */
.profile-soft .workspace {
    -fx-background-color: -color-bg-base;
    -fx-background-radius: 12px;
    -fx-background-insets: 0;
}

/* Button: nền + viền cùng radius; focus ring mềm đồng tâm (8 + 3 = 11) */
.profile-soft .btn-primary,
.profile-soft .button {
    -fx-background-radius: 8px;
    -fx-border-radius: 8px;
}
.profile-soft .btn-primary:focused {
    -fx-background-color: -color-focus-soft, -color-accent-fill;
    -fx-background-insets: -3, 0;
    -fx-background-radius: 11px, 8px;
    -fx-border-color: transparent;
}

/* Dòng chọn bo góc, thụt vào hai bên */
.profile-soft .table-row-cell:selected {
    -fx-background-color: -color-accent-fill;
    -fx-background-insets: 1 8;
    -fx-background-radius: 6px;
}

/* Lớp nổi: một shadow rộng và nhẹ */
.profile-soft .context-menu,
.profile-soft .dialog-pane {
    -fx-background-color: -color-bg-raised;
    -fx-background-radius: 12px;
    -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.20), 24, 0, 0, 8);
}
```

---

**Ghi chú cuối:** nếu bạn gửi cho tôi cấu trúc `src/` và 1–2 file FXML hiện tại, tôi có thể chuyển các nguyên tắc trên thành danh sách refactor cụ thể theo từng màn hình.