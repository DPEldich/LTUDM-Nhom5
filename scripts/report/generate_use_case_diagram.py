import os
import subprocess

def generate_use_case_diagram():
    img_dir = r"d:\java\ltudm\doan\LapTrinhUngDungMang-master\LTUDM-Nhom5\scripts\report\images"
    os.makedirs(img_dir, exist_ok=True)
    svg_path = os.path.join(img_dir, "so_do_use_case_tong_quat.svg")
    png_path = os.path.join(img_dir, "so_do_use_case_tong_quat.png")

    svg_content = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1150 640" width="1150" height="640">
  <defs>
    <style>
      .main-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 16px; font-weight: bold; fill: #1E1B4B; }
      .zone-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 13px; font-weight: bold; fill: #374151; letter-spacing: 0.5px; }
      .actor-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 13.5px; font-weight: bold; }
      .actor-sub { font-family: 'Segoe UI', Arial, sans-serif; font-size: 11.5px; }
      .uc-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 12px; font-weight: bold; }
      .uc-tag { font-family: 'Segoe UI', Arial, sans-serif; font-size: 10.5px; }
      .edge-label { font-family: 'Consolas', monospace; font-size: 11px; fill: #6B7280; font-weight: bold; }
      .arrow-blue { stroke: #2563EB; stroke-width: 1.8; fill: none; marker-end: url(#arrow-blue-end); }
      .arrow-green { stroke: #059669; stroke-width: 1.8; fill: none; marker-end: url(#arrow-green-end); }
      .arrow-purple { stroke: #7C3AED; stroke-width: 2.2; fill: none; marker-end: url(#arrow-purple-end); }
      .arrow-dash { stroke: #6B7280; stroke-width: 1.5; stroke-dasharray: 4,3; fill: none; marker-end: url(#arrow-dash-end); }
      .arrow-ext { stroke: #DC2626; stroke-width: 1.5; fill: none; marker-end: url(#arrow-ext-end); }
      .arrow-db { stroke: #0D9488; stroke-width: 1.5; fill: none; marker-end: url(#arrow-db-end); }
    </style>
    <marker id="arrow-blue-end" markerWidth="7" markerHeight="5" refX="6" refY="2.5" orient="auto">
      <polygon points="0 0, 7 2.5, 0 5" fill="#2563EB" />
    </marker>
    <marker id="arrow-green-end" markerWidth="7" markerHeight="5" refX="6" refY="2.5" orient="auto">
      <polygon points="0 0, 7 2.5, 0 5" fill="#059669" />
    </marker>
    <marker id="arrow-purple-end" markerWidth="8" markerHeight="6" refX="7" refY="3" orient="auto">
      <polygon points="0 0, 8 3, 0 6" fill="#7C3AED" />
    </marker>
    <marker id="arrow-dash-end" markerWidth="6" markerHeight="4" refX="5" refY="2" orient="auto">
      <polygon points="0 0, 6 2, 0 4" fill="#6B7280" />
    </marker>
    <marker id="arrow-ext-end" markerWidth="6" markerHeight="4" refX="5" refY="2" orient="auto">
      <polygon points="0 0, 6 2, 0 4" fill="#DC2626" />
    </marker>
    <marker id="arrow-db-end" markerWidth="6" markerHeight="4" refX="5" refY="2" orient="auto">
      <polygon points="0 0, 6 2, 0 4" fill="#0D9488" />
    </marker>
    <filter id="card-shadow" x="-3%" y="-3%" width="106%" height="108%" filterUnits="userSpaceOnUse">
      <feDropShadow dx="1" dy="2" stdDeviation="2" flood-color="#000" flood-opacity="0.07" />
    </filter>
  </defs>

  <!-- Background -->
  <rect width="1150" height="640" fill="#FFFFFF" rx="12" />

  <!-- Tiêu đề sơ đồ -->
  <text x="575" y="32" text-anchor="middle" class="main-title">SƠ ĐỒ USE CASE TỔNG QUÁT: KHÁCH VÃNG LAI (TRƯỚC) &rarr; NGƯỜI DÙNG HỆ THỐNG (SAU)</text>

  <!-- ==================== PHẦN 1: KHÁCH VÃNG LAI ==================== -->
  <rect x="25" y="55" width="460" height="560" rx="10" fill="#F8FAFC" stroke="#93C5FD" stroke-width="1.8" />
  <rect x="25" y="55" width="460" height="34" rx="10" fill="#EFF6FF" />
  <text x="255" y="78" text-anchor="middle" class="zone-title" fill="#1E40AF">PHẦN 1 (TRƯỚC): KHÁCH VÃNG LAI &amp; TÍNH NĂNG MỞ</text>

  <!-- Actor: Khách vãng lai -->
  <g filter="url(#card-shadow)">
    <rect x="45" y="105" width="140" height="85" rx="8" fill="#EBF3FB" stroke="#1D4ED8" stroke-width="2" />
    <circle cx="115" cy="128" r="14" fill="#DBEAFE" stroke="#1D4ED8" stroke-width="1.5" />
    <circle cx="115" cy="125" r="5" fill="#1D4ED8" />
    <path d="M 106 139 A 9 9 0 0 1 124 139 Z" fill="#1D4ED8" />
    <text x="115" y="158" text-anchor="middle" class="actor-title" fill="#1E3A8A">Khách vãng lai</text>
    <text x="115" y="174" text-anchor="middle" class="actor-sub" fill="#3B82F6">(Guest Actor)</text>
  </g>

  <!-- Use cases Guest: Trải nghiệm -->
  <!-- UC 1: Xem danh mục thuật toán -->
  <g filter="url(#card-shadow)">
    <rect x="235" y="105" width="220" height="42" rx="21" fill="#FEF3C7" stroke="#D97706" stroke-width="1.5" />
    <text x="345" y="131" text-anchor="middle" class="uc-title" fill="#92400E">Xem danh mục thuật toán</text>
  </g>

  <!-- UC 2: Chạy mô phỏng từng bước -->
  <g filter="url(#card-shadow)">
    <rect x="235" y="165" width="220" height="42" rx="21" fill="#FEF3C7" stroke="#D97706" stroke-width="1.5" />
    <text x="345" y="191" text-anchor="middle" class="uc-title" fill="#92400E">Chạy mô phỏng từng bước</text>
  </g>

  <!-- UC 3: Nhập dữ liệu kiểm thử -->
  <g filter="url(#card-shadow)">
    <rect x="235" y="225" width="220" height="42" rx="21" fill="#FEF3C7" stroke="#D97706" stroke-width="1.5" stroke-dasharray="3,2" />
    <text x="345" y="251" text-anchor="middle" class="uc-title" fill="#92400E">Nhập dữ liệu kiểm thử</text>
  </g>

  <!-- Use cases Guest: Đăng ký & Xác thực -->
  <!-- UC 4: Đăng ký tài khoản -->
  <g filter="url(#card-shadow)">
    <rect x="235" y="305" width="220" height="42" rx="21" fill="#FEF3C7" stroke="#D97706" stroke-width="1.5" />
    <text x="345" y="331" text-anchor="middle" class="uc-title" fill="#92400E">Đăng ký tài khoản</text>
  </g>

  <!-- UC 5: Quên mật khẩu -->
  <g filter="url(#card-shadow)">
    <rect x="235" y="365" width="220" height="42" rx="21" fill="#FEF3C7" stroke="#D97706" stroke-width="1.5" />
    <text x="345" y="391" text-anchor="middle" class="uc-title" fill="#92400E">Quên mật khẩu</text>
  </g>

  <!-- UC 6: Xác thực OTP qua Email -->
  <g filter="url(#card-shadow)">
    <rect x="235" y="425" width="220" height="42" rx="21" fill="#FEF3C7" stroke="#D97706" stroke-width="1.5" stroke-dasharray="3,2" />
    <text x="345" y="451" text-anchor="middle" class="uc-title" fill="#92400E">Xác thực OTP qua Email</text>
  </g>

  <!-- UC 7: CẦU NỐI ĐĂNG NHẬP -->
  <g filter="url(#card-shadow)">
    <rect x="235" y="515" width="220" height="52" rx="26" fill="#FDE68A" stroke="#B45309" stroke-width="2.5" />
    <text x="345" y="538" text-anchor="middle" class="uc-title" font-size="13px" fill="#78350F">ĐĂNG NHẬP HỆ THỐNG</text>
    <text x="345" y="555" text-anchor="middle" font-size="11px" fill="#92400E">(Trao khóa lai AES-GCM)</text>
  </g>

  <!-- Mũi tên tương tác Guest -->
  <path d="M 185 130 L 235 126" class="arrow-blue" />
  <path d="M 185 145 L 235 186" class="arrow-blue" />
  <path d="M 140 190 L 140 326 L 235 326" class="arrow-blue" />
  <path d="M 130 190 L 130 386 L 235 386" class="arrow-blue" />
  <path d="M 115 190 L 115 541 L 235 541" class="arrow-blue" />

  <!-- Include nội tại Guest -->
  <path d="M 345 207 L 345 225" class="arrow-dash" />
  <rect x="315" y="210" width="60" height="15" fill="#FFFFFF" rx="3" />
  <text x="345" y="221" text-anchor="middle" class="edge-label">&lt;&lt;include&gt;&gt;</text>

  <path d="M 345 347 L 345 425" class="arrow-dash" />
  <path d="M 345 407 L 345 425" class="arrow-dash" />
  <rect x="315" y="375" width="60" height="15" fill="#FFFFFF" rx="3" />
  <text x="345" y="386" text-anchor="middle" class="edge-label">&lt;&lt;include&gt;&gt;</text>

  <!-- ==================== CẦU NỐI CHUYỂN TIẾP (LOGIN -> USER) ==================== -->
  <path d="M 455 541 L 530 541 L 530 200 L 555 200" class="arrow-purple" />
  <rect x="465" y="355" width="130" height="20" rx="4" fill="#FAF5FF" stroke="#A855F7" stroke-width="1" />
  <text x="530" y="369" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="11" font-weight="bold" fill="#6B21A8">&lt;&lt;xác thực thành công&gt;&gt;</text>

  <!-- ==================== PHẦN 2: NGƯỜI DÙNG HỆ THỐNG ==================== -->
  <rect x="525" y="55" width="410" height="560" rx="10" fill="#F8FAFC" stroke="#A7F3D0" stroke-width="1.8" />
  <rect x="525" y="55" width="410" height="34" rx="10" fill="#ECFDF5" />
  <text x="730" y="78" text-anchor="middle" class="zone-title" fill="#065F46">PHẦN 2 (SAU): NGƯỜI DÙNG HỆ THỐNG &amp; ĐẶC QUYỀN</text>

  <!-- Actor: Người dùng hệ thống -->
  <g filter="url(#card-shadow)">
    <rect x="555" y="155" width="145" height="90" rx="8" fill="#ECFDF5" stroke="#059669" stroke-width="2" />
    <circle cx="627" cy="180" r="14" fill="#A7F3D0" stroke="#059669" stroke-width="1.5" />
    <circle cx="627" cy="177" r="5" fill="#059669" />
    <path d="M 618 191 A 9 9 0 0 1 636 191 Z" fill="#059669" />
    <text x="627" y="210" text-anchor="middle" class="actor-title" fill="#064E3B">Người dùng</text>
    <text x="627" y="226" text-anchor="middle" class="actor-title" fill="#064E3B">hệ thống</text>
    <text x="627" y="240" text-anchor="middle" class="actor-sub" fill="#059669">(Authenticated)</text>
  </g>

  <!-- Use cases Member -->
  <!-- UC M1: Quản lý bộ dữ liệu cá nhân -->
  <g filter="url(#card-shadow)">
    <rect x="740" y="115" width="180" height="42" rx="21" fill="#F3E8FD" stroke="#7B1FA2" stroke-width="1.5" />
    <text x="830" y="141" text-anchor="middle" class="uc-title" fill="#4A148C">Quản lý bộ dữ liệu cá nhân</text>
  </g>

  <!-- UC M2: Đánh giá / Yêu thích bộ dữ liệu -->
  <g filter="url(#card-shadow)">
    <rect x="740" y="185" width="180" height="42" rx="21" fill="#F3E8FD" stroke="#7B1FA2" stroke-width="1.5" />
    <text x="830" y="211" text-anchor="middle" class="uc-title" fill="#4A148C">Đánh giá / Yêu thích dataset</text>
  </g>

  <!-- UC M3: Xuất lịch sử vết (JSON) -->
  <g filter="url(#card-shadow)">
    <rect x="740" y="255" width="180" height="42" rx="21" fill="#F3E8FD" stroke="#7B1FA2" stroke-width="1.5" />
    <text x="830" y="281" text-anchor="middle" class="uc-title" fill="#4A148C">Xuất lịch sử vết (JSON)</text>
  </g>

  <!-- UC M4: Xem thống kê cá nhân -->
  <g filter="url(#card-shadow)">
    <rect x="740" y="325" width="180" height="42" rx="21" fill="#F3E8FD" stroke="#7B1FA2" stroke-width="1.5" />
    <text x="830" y="351" text-anchor="middle" class="uc-title" fill="#4A148C">Xem thống kê cá nhân</text>
  </g>

  <!-- UC M5: Đăng xuất an toàn -->
  <g filter="url(#card-shadow)">
    <rect x="740" y="405" width="180" height="42" rx="21" fill="#F3E8FD" stroke="#7B1FA2" stroke-width="1.5" />
    <text x="830" y="431" text-anchor="middle" class="uc-title" fill="#4A148C">Đăng xuất an toàn</text>
  </g>

  <!-- Mũi tên tương tác Member -->
  <path d="M 700 185 L 740 136" class="arrow-green" />
  <path d="M 700 200 L 740 206" class="arrow-green" />
  <path d="M 700 215 L 740 276" class="arrow-green" />
  <path d="M 670 245 L 670 346 L 740 346" class="arrow-green" />
  <path d="M 640 245 L 640 426 L 740 426" class="arrow-green" />

  <!-- ==================== PHẦN 3: DỊCH VỤ NGOÀI ==================== -->
  <rect x="965" y="55" width="165" height="560" rx="10" fill="#F8FAFC" stroke="#CBD5E1" stroke-width="1.8" />
  <rect x="965" y="55" width="165" height="34" rx="10" fill="#F1F5F9" />
  <text x="1047" y="78" text-anchor="middle" class="zone-title" fill="#475569">DỊCH VỤ NGOÀI</text>

  <!-- Service: Gmail SMTP -->
  <g filter="url(#card-shadow)">
    <rect x="980" y="240" width="135" height="75" rx="8" fill="#FEF2F2" stroke="#DC2626" stroke-width="2" />
    <text x="1047" y="270" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="13px" font-weight="bold" fill="#991B1B">Gmail SMTP</text>
    <text x="1047" y="292" text-anchor="middle" font-size="11px" fill="#B91C1C">Gửi mã OTP</text>
  </g>

  <!-- Service: PostgreSQL Database -->
  <g filter="url(#card-shadow)">
    <rect x="980" y="370" width="135" height="85" rx="8" fill="#F0FDFA" stroke="#0D9488" stroke-width="2" />
    <text x="1047" y="400" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="13px" font-weight="bold" fill="#115E59">PostgreSQL</text>
    <text x="1047" y="420" text-anchor="middle" font-size="11px" fill="#0F766E">Lưu trữ tài khoản</text>
    <text x="1047" y="438" text-anchor="middle" font-size="11px" fill="#0F766E">&amp; Bộ dữ liệu</text>
  </g>

  <!-- Kết nối sang Dịch vụ ngoài -->
  <!-- OTP -> Mail -->
  <path d="M 455 446 L 500 446 L 500 277 L 980 277" class="arrow-ext" />
  <!-- Dataset -> DB -->
  <path d="M 920 136 L 950 136 L 950 395 L 980 395" class="arrow-db" />
  <!-- Star -> DB -->
  <path d="M 920 206 L 940 206 L 940 412 L 980 412" class="arrow-db" />
  <!-- Stats -> DB -->
  <path d="M 920 346 L 960 346 L 960 430 L 980 430" class="arrow-db" />

</svg>"""

    with open(svg_path, "w", encoding="utf-8") as f:
        f.write(svg_content)
    print(f"Generated SVG: {svg_path}")

    # Render PNG
    edge_bin = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
    temp_html = svg_path + ".html"
    with open(temp_html, "w", encoding="utf-8") as f:
        f.write(f'<!DOCTYPE html><html><body style="margin:0;display:flex;align-items:center;justify-content:center;background:#fff;">{svg_content}</body></html>')

    cmd = [edge_bin, "--headless", "--disable-gpu", f"--screenshot={png_path}", "--window-size=1150,640", temp_html]
    res = subprocess.run(cmd, capture_output=True, text=True, timeout=15)
    if os.path.exists(temp_html):
        os.remove(temp_html)

    if os.path.exists(png_path) and os.path.getsize(png_path) > 0:
        print(f"Generated PNG: {png_path} ({os.path.getsize(png_path)} bytes)")

if __name__ == "__main__":
    generate_use_case_diagram()
