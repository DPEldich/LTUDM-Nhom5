# AUTH-02 Changelog

## Typography & Visual Hierarchy Refinement

### 1. Typography Adjustments
- **App Identity:** Đổi tên hiển thị từ 20px xuống 14px Semibold (Class: `.auth-brand-name`).
- **Title / Subtitle:** Giữ Title 24px Bold (`.auth-title`). Cắt bớt phần Subtitle phụ dài dòng:
  - "Đăng nhập để vào không gian làm việc." → "Tiếp tục vào Algorithm Studio."
  - "Nhập thông tin cá nhân để bắt đầu." → "Tạo tài khoản để bắt đầu."
- **Field Labels:** Giảm font size của label từ 13px xuống 12px (`.auth-field-label`), giữ Bold để tạo sự phân tầng nhẹ (subtle separation) với text input (13px Regular).
- **Trường nhập liệu (Fields):** Loại bỏ dấu hoa thị `*` trong label của form Đăng ký để giảm nhiễu trực quan. Mọi trường đều thiết yếu, label đơn giản hóa: "Username" → "Tên đăng nhập", "Password" → "Mật khẩu", "Họ tên" → "Họ và tên".

### 2. Spacing & Rhythm (Grid 4-8-12-16-24-32)
- **Card Constraints (`auth.css`):**
  - Tinh chỉnh padding Card từ `32px` xuống `24px` để ôm gọn form hơn.
  - Border radius giảm từ `16px` xuống `12px`.
  - Khoảng cách Brand -> Segmented/Form Region: `20px`.
- **Form Fields:** 
  - Đổi khoảng cách giữa các VBox field: `12px` → `16px` để tạo độ thở (breathing room).
  - Khoảng cách từ Title tới Group input đầu tiên: `16px`.

### 3. Segmented Control Refinement
- Tinh chỉnh padding tổng `.auth-segmented-box` thành `3px`, bỏ border cũ đi để tạo cảm giác "tonal container".
- Nút Segment (`.auth-segment-btn`): font size 13px Normal.
- Nút Segment được chọn (`.auth-segment-btn-active`): Font-weight Bold, background-color `-color-bg-base`, kết hợp một lớp bóng rất mỏng `-fx-effect: dropshadow` (2px blur, 1px spread, độ đục 8%) để tạo độ nổi nhẹ (raised surface) mà không cần border thô. 

### 4. Brand Block Polish
- Kích thước Logo thu gọn từ `40px` xuống `32px`, radius `8px` (`.auth-brand-mark`).
- Label name đặt trực tiếp dưới logo, tạo sự gọn gàng cho khu vực identity.

### 5. Call-To-Action (CTA)
- `btnSubmitLogin` và `btnSubmitRegister`: Height cố định ở `36px` (trước đó là 40px), đảm bảo nhịp nhàng với chiều cao của Text Fields (36px).

### 6. Light / Dark Parity
- CSS được giữ sạch. Mọi giá trị được kế thừa từ UX-02 components và tokens (`-color-bg-base`, `-color-separator`, `-color-bg-control`). 
- Không phát sinh hardcoded hex màu. Không bị lỗi white/black block.
