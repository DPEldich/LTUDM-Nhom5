import os
import subprocess

def create_svg_diagrams(output_dir):
    os.makedirs(output_dir, exist_ok=True)

    # 1. Diagram 1: Sơ đồ mô hình xử lý đồng thời (Chương 2)
    svg_concurrency = '''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 850 560" width="850" height="560">
  <defs>
    <style>
      .title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 15px; font-weight: bold; fill: #1E1B4B; }
      .desc { font-family: 'Segoe UI', Arial, sans-serif; font-size: 12.5px; fill: #374151; }
      .code { font-family: 'Consolas', monospace; font-size: 12px; fill: #4F46E5; font-weight: bold; }
      .arrow { stroke: #4F46E5; stroke-width: 2.5; fill: none; marker-end: url(#arrowhead); }
      .dash-arrow { stroke: #DC2626; stroke-width: 2; stroke-dasharray: 5,5; fill: none; marker-end: url(#redarrow); }
      .header-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 13px; font-weight: bold; fill: #4338CA; text-transform: uppercase; letter-spacing: 0.5px; }
    </style>
    <marker id="arrowhead" markerWidth="8" markerHeight="6" refX="7" refY="3" orient="auto">
      <polygon points="0 0, 8 3, 0 6" fill="#4F46E5" />
    </marker>
    <marker id="redarrow" markerWidth="8" markerHeight="6" refX="7" refY="3" orient="auto">
      <polygon points="0 0, 8 3, 0 6" fill="#DC2626" />
    </marker>
    <filter id="shadow" x="-5%" y="-5%" width="110%" height="115%" filterUnits="userSpaceOnUse">
      <feDropShadow dx="1" dy="2" stdDeviation="2.5" flood-color="#000" flood-opacity="0.08" />
    </filter>
  </defs>

  <!-- Background Canvas -->
  <rect width="850" height="560" fill="#FFFFFF" rx="12" />

  <!-- Tầng 1: Accept Loop -->
  <rect x="180" y="25" width="490" height="75" rx="8" fill="#EEF2FF" stroke="#6366F1" stroke-width="2" filter="url(#shadow)" />
  <text x="425" y="50" text-anchor="middle" class="title">1. TẦNG TIẾP NHẬN KẾT NỐI (ACCEPT LOOP)</text>
  <text x="425" y="70" text-anchor="middle" class="desc">Luồng đơn duy nhất chạy vòng lặp vô hạn <tspan class="code">ServerSocket.accept()</tspan> tại cổng 5050</text>
  <text x="425" y="88" text-anchor="middle" class="desc">Tiếp nhận socket mới và khởi tạo ngữ cảnh phiên làm việc</text>

  <!-- Mũi tên 1 -> 2 -->
  <path d="M 425 100 L 425 140" class="arrow" />
  <rect x="360" y="112" width="130" height="18" rx="4" fill="#FFFFFF" stroke="#C7D2FE" stroke-width="1" />
  <text x="425" y="125" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="11" fill="#4338CA">Tạo Socket Client</text>

  <!-- Tầng 2: I/O Worker per connection -->
  <rect x="130" y="140" width="590" height="85" rx="8" fill="#FAF5FF" stroke="#A855F7" stroke-width="2" filter="url(#shadow)" />
  <text x="425" y="166" text-anchor="middle" class="title" fill="#581C87">2. TẦNG I/O MẠNG (CONNECTION HANDLER - 1 LUỒNG / SOCKET)</text>
  <text x="425" y="188" text-anchor="middle" class="desc">• Đọc/ghi khung tin tiền tố độ dài 4-byte bằng chế độ đọc chặn (<tspan class="code">blocking read</tspan>)</text>
  <text x="425" y="208" text-anchor="middle" class="desc">• Giải mã đối xứng <tspan class="code">AES-256-GCM</tspan>, xác thực thẻ Tag 128-bit &amp; số thứ tự Sequence chống phát lại</text>

  <!-- Mũi tên 2 -> 3 -->
  <path d="M 425 225 L 425 265" class="arrow" />
  <rect x="350" y="237" width="150" height="18" rx="4" fill="#FFFFFF" stroke="#DDD6FE" stroke-width="1" />
  <text x="425" y="250" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="11" fill="#6B21A8">Đóng gói Task Callable</text>

  <!-- Tầng 3: ServerComputePool Container -->
  <rect x="40" y="265" width="770" height="270" rx="10" fill="#F8FAFC" stroke="#059669" stroke-width="2" stroke-dasharray="8,4" />
  <text x="65" y="292" class="header-title" fill="#065F46">3. TẦNG TÍNH TOÁN &amp; CƠ SỞ DỮ LIỆU (ServerComputePool - ThreadPoolExecutor)</text>

  <!-- 3.1 Bounded Queue -->
  <rect x="65" y="310" width="460" height="90" rx="8" fill="#FFFBEB" stroke="#F59E0B" stroke-width="1.8" filter="url(#shadow)" />
  <text x="295" y="333" text-anchor="middle" class="title" fill="#92400E">Hàng đợi có giới hạn (ArrayBlockingQueue)</text>
  <text x="295" y="355" text-anchor="middle" class="desc">• Chứa các tác vụ tính toán đang chờ phục vụ</text>
  <text x="295" y="375" text-anchor="middle" class="desc"><tspan font-weight="bold" fill="#B45309">Cơ chế áp lực ngược (Backpressure):</tspan> Từ chối với lỗi <tspan class="code" fill="#B45309">SERVER_BUSY</tspan> khi đầy</text>
  <text x="295" y="392" text-anchor="middle" font-size="11" fill="#6B7280">(Bảo vệ máy chủ không bị tràn bộ nhớ OutOfMemoryError)</text>

  <!-- 3.2 Monotonic Timeout Watchdog -->
  <rect x="550" y="310" width="235" height="90" rx="8" fill="#FEF2F2" stroke="#EF4444" stroke-width="1.8" filter="url(#shadow)" />
  <text x="667" y="333" text-anchor="middle" class="title" fill="#991B1B">Watchdog Giám Sát</text>
  <text x="667" y="355" text-anchor="middle" class="desc">Dùng <tspan class="code" fill="#B91C1C">System.nanoTime()</tspan></text>
  <text x="667" y="375" text-anchor="middle" class="desc">Kiểm soát thời hạn tối đa</text>
  <text x="667" y="392" text-anchor="middle" font-size="11" fill="#DC2626">Ngắt luồng khi quá hạn / rớt mạng</text>

  <!-- Mũi tên từ Queue xuống Worker -->
  <path d="M 295 400 L 295 430" class="arrow" />

  <!-- Mũi tên từ Watchdog sang Worker -->
  <path d="M 667 400 L 667 470 L 600 470" class="dash-arrow" />
  <text x="675" y="445" font-family="'Segoe UI', Arial" font-size="11" fill="#DC2626">future.cancel(true)</text>

  <!-- 3.3 Worker Threads -->
  <rect x="65" y="430" width="530" height="90" rx="8" fill="#ECFDF5" stroke="#10B981" stroke-width="2" filter="url(#shadow)" />
  <text x="330" y="455" text-anchor="middle" class="title" fill="#065F46">Nhóm luồng Worker xử lý nghiệp vụ (Worker Threads)</text>
  <text x="330" y="478" text-anchor="middle" class="desc">• <tspan font-weight="bold">Giải thuật Đồ thị:</tspan> Dijkstra, A* Heuristic khoảng cách Euclid</text>
  <text x="330" y="497" text-anchor="middle" class="desc">• <tspan font-weight="bold">Lập lịch CPU &amp; Trace:</tspan> FCFS, SJF, Priority, RR, SRTF, MLFQ (3 hàng đợi + Boost)</text>
  <text x="330" y="514" text-anchor="middle" class="desc">• <tspan font-weight="bold">Cơ sở dữ liệu:</tspan> Truy vấn PostgreSQL qua HikariCP Connection Pool (ACID)</text>
</svg>'''

    with open(os.path.join(output_dir, "so_do_mo_hinh_dong_thoi.svg"), "w", encoding="utf-8") as f:
        f.write(svg_concurrency)

    # 2. Diagram 2: Cấu trúc khung truyền nhị phân (Chương 2)
    svg_framing = '''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 850 360" width="850" height="360">
  <defs>
    <style>
      .box-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 14px; font-weight: bold; }
      .box-desc { font-family: 'Segoe UI', Arial, sans-serif; font-size: 12px; fill: #374151; }
      .field-name { font-family: 'Consolas', monospace; font-size: 11.5px; font-weight: bold; }
      .bracket-text { font-family: 'Segoe UI', Arial, sans-serif; font-size: 13px; font-weight: bold; fill: #4338CA; }
    </style>
    <filter id="shadow2" x="-4%" y="-5%" width="108%" height="115%" filterUnits="userSpaceOnUse">
      <feDropShadow dx="1" dy="2" stdDeviation="2" flood-color="#000" flood-opacity="0.08" />
    </filter>
  </defs>

  <rect width="850" height="360" fill="#FFFFFF" rx="12" />

  <!-- Tiêu đề tổng quát -->
  <text x="425" y="32" text-anchor="middle" font-family="'Segoe UI', Arial, sans-serif" font-size="15" font-weight="bold" fill="#1E1B4B">CẤU TRÚC KHUNG TRUYỀN NHỊ PHÂN TẦNG GIAO VẬN (TCP LENGTH-PREFIXED FRAME)</text>

  <!-- Khung bao toàn bộ -->
  <rect x="25" y="55" width="800" height="245" rx="10" fill="#F8FAFC" stroke="#94A3B8" stroke-width="1.5" />

  <!-- Phần 1: Tiền tố độ dài (Length Prefix) -->
  <rect x="45" y="80" width="180" height="150" rx="8" fill="#FEF3C7" stroke="#D97706" stroke-width="2" filter="url(#shadow2)" />
  <text x="135" y="108" text-anchor="middle" class="box-title" fill="#92400E">TIỀN TỐ ĐỘ DÀI L</text>
  <rect x="65" y="120" width="140" height="24" rx="4" fill="#FDE68A" />
  <text x="135" y="136" text-anchor="middle" font-family="'Consolas', monospace" font-size="12" font-weight="bold" fill="#78350F">4 byte (Big-Endian)</text>
  <text x="135" y="165" text-anchor="middle" class="box-desc">Xác định kích thước chính xác</text>
  <text x="135" y="183" text-anchor="middle" class="box-desc">của phần thân khung tin</text>
  <text x="135" y="202" text-anchor="middle" font-size="11" fill="#B45309">Ngân sách: 32K / 4M / 16M</text>
  <text x="135" y="218" text-anchor="middle" font-size="10.5" fill="#6B7280">(Chống tràn bộ nhớ DoS)</text>

  <!-- Dấu cộng nối -->
  <text x="238" y="160" font-family="'Segoe UI', Arial" font-size="22" font-weight="bold" fill="#64748B">+</text>

  <!-- Phần 2: Thân khung tin (Body: L byte) -->
  <rect x="255" y="80" width="550" height="150" rx="8" fill="#F1F5F9" stroke="#4F46E5" stroke-width="2" filter="url(#shadow2)" />
  <text x="530" y="105" text-anchor="middle" class="box-title" fill="#312E81">THÂN KHUNG TIN ĐÃ ĐƯỢC BẢO MẬT (ĐÚNG L BYTE)</text>

  <!-- 2.1 Header AAD -->
  <rect x="270" y="120" width="165" height="98" rx="6" fill="#EEF2FF" stroke="#6366F1" stroke-width="1.5" />
  <text x="352" y="140" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="12.5" font-weight="bold" fill="#3730A3">Header AAD (Bản rõ)</text>
  <text x="352" y="157" text-anchor="middle" font-family="'Consolas', monospace" font-size="11" font-weight="bold" fill="#4338CA">29 byte</text>
  <text x="280" y="175" class="box-desc">• Version (1B) + Dir (1B)</text>
  <text x="280" y="192" class="box-desc">• Session ID (16B)</text>
  <text x="280" y="209" class="box-desc">• Sequence Number (8B)</text>

  <!-- 2.2 Encrypted JSON Payload -->
  <rect x="445" y="120" width="225" height="98" rx="6" fill="#FAF5FF" stroke="#A855F7" stroke-width="1.5" />
  <text x="557" y="140" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="12.5" font-weight="bold" fill="#6B21A8">Payload JSON Mã Hóa</text>
  <text x="557" y="157" text-anchor="middle" font-family="'Consolas', monospace" font-size="11" font-weight="bold" fill="#7E22CE">N byte (AES-256-GCM)</text>
  <text x="455" y="175" class="box-desc">• Chuỗi UTF-8 DTO nén</text>
  <text x="455" y="192" class="box-desc">• Request / Response envelope</text>
  <text x="455" y="209" class="box-desc">• Chống nghe lén dữ liệu</text>

  <!-- 2.3 GCM Authentication Tag -->
  <rect x="680" y="120" width="112" height="98" rx="6" fill="#ECFDF5" stroke="#10B981" stroke-width="1.5" />
  <text x="736" y="140" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="12" font-weight="bold" fill="#065F46">Tag GCM</text>
  <text x="736" y="157" text-anchor="middle" font-family="'Consolas', monospace" font-size="11" font-weight="bold" fill="#047857">16 byte</text>
  <text x="686" y="177" font-size="11" fill="#374151">• 128-bit MAC</text>
  <text x="686" y="194" font-size="11" fill="#374151">• Xác thực AAD</text>
  <text x="686" y="210" font-size="11" fill="#374151">  + Ciphertext</text>

  <!-- Chú thích công thức bên dưới -->
  <rect x="180" y="245" width="490" height="42" rx="6" fill="#EFF6FF" stroke="#BFDBFE" stroke-width="1" />
  <text x="425" y="263" text-anchor="middle" class="bracket-text">Công thức tính chiều dài: L = 29 byte (AAD) + N byte (JSON mã hóa) + 16 byte (GCM Tag)</text>
  <text x="425" y="279" text-anchor="middle" font-size="11.5" fill="#4B5563">Ranh giới gói tin được xác định dứt khoát qua byte count, không phụ thuộc ký tự phân cách \n hoặc }</text>

  <text x="425" y="335" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="12" font-style="italic" fill="#4B5563">Hình 2.2: Quy cách đóng gói khung truyền nhị phân tầng giao vận trong hệ thống AlgoVisual</text>
</svg>'''

    with open(os.path.join(output_dir, "so_do_khung_truyen_nhi_phan.svg"), "w", encoding="utf-8") as f:
        f.write(svg_framing)

    # 3. Diagram 3: Sơ đồ kiến trúc tổng thể Client - Server (Chương 1)
    svg_arch = '''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 850 480" width="850" height="480">
  <defs>
    <style>
      .arch-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 14.5px; font-weight: bold; }
      .arch-desc { font-family: 'Segoe UI', Arial, sans-serif; font-size: 12px; fill: #374151; }
      .code-sm { font-family: 'Consolas', monospace; font-size: 11.5px; font-weight: bold; fill: #4F46E5; }
    </style>
    <filter id="shadow3" x="-3%" y="-4%" width="106%" height="112%" filterUnits="userSpaceOnUse">
      <feDropShadow dx="1" dy="2" stdDeviation="2" flood-color="#000" flood-opacity="0.08" />
    </filter>
  </defs>

  <rect width="850" height="480" fill="#FFFFFF" rx="12" />
  <text x="425" y="30" text-anchor="middle" font-family="'Segoe UI', Arial, sans-serif" font-size="15" font-weight="bold" fill="#1E1B4B">KIẾN TRÚC TỔNG THỂ HỆ THỐNG MẠNG PHÂN TÁN ALGOVISUAL</text>

  <!-- Cột 1: Client JavaFX -->
  <rect x="35" y="55" width="245" height="375" rx="8" fill="#EFF6FF" stroke="#3B82F6" stroke-width="2" filter="url(#shadow3)" />
  <rect x="35" y="55" width="245" height="40" rx="8" fill="#DBEAFE" />
  <text x="157" y="80" text-anchor="middle" class="arch-title" fill="#1E40AF">CLIENT (JAVAFX 17+)</text>
  
  <rect x="48" y="105" width="219" height="70" rx="6" fill="#FFFFFF" stroke="#BFDBFE" />
  <text x="157" y="125" text-anchor="middle" font-weight="bold" font-size="12" fill="#1E3A8A">Giao diện hiện đại Liquid Glass</text>
  <text x="58" y="145" class="arch-desc">• Thanh WindowChrome không viền</text>
  <text x="58" y="162" class="arch-desc">• Nhúng font chữ Google Sans</text>

  <rect x="48" y="185" width="219" height="110" rx="6" fill="#FFFFFF" stroke="#BFDBFE" />
  <text x="157" y="205" text-anchor="middle" font-weight="bold" font-size="12" fill="#1E3A8A">Không gian làm việc &amp; Đồ họa</text>
  <text x="58" y="225" class="arch-desc">• Graph Canvas (kéo thả đỉnh 2D)</text>
  <text x="58" y="242" class="arch-desc">• Biểu đồ đoạn Gantt Chart 60 FPS</text>
  <text x="58" y="259" class="arch-desc">• Trình phát mô phỏng từng bước</text>
  <text x="58" y="276" class="arch-desc">• Thư viện Dataset &amp; Đánh dấu Star</text>

  <rect x="48" y="305" width="219" height="105" rx="6" fill="#FFFFFF" stroke="#BFDBFE" />
  <text x="157" y="325" text-anchor="middle" font-weight="bold" font-size="12" fill="#1E3A8A">Điều phối mạng bất đồng bộ</text>
  <text x="58" y="345" class="arch-desc">• Remote Client Transport</text>
  <text x="58" y="362" class="arch-desc">• Luồng nền CompletableFuture</text>
  <text x="58" y="379" class="arch-desc">• Generation Token chống rò luồng</text>
  <text x="58" y="396" class="arch-desc">• Public Key Pinning (SHA-256 SPKI)</text>

  <!-- Cột 2: Kênh truyền TCP -->
  <rect x="315" y="115" width="220" height="255" rx="8" fill="#FEF3C7" stroke="#F59E0B" stroke-width="2" filter="url(#shadow3)" />
  <text x="425" y="145" text-anchor="middle" class="arch-title" fill="#92400E">KÊNH MẠNG BẢO MẬT</text>
  <text x="425" y="165" text-anchor="middle" font-family="'Consolas', monospace" font-size="12" font-weight="bold" fill="#B45309">Socket TCP Port 5050</text>
  
  <line x1="330" y1="180" x2="520" y2="180" stroke="#FDE68A" stroke-width="1.5" />
  
  <text x="330" y="202" class="arch-desc">• Bắt tay lai <tspan font-weight="bold">RSA-3072 OAEP</tspan></text>
  <text x="330" y="222" class="arch-desc">• Mã hóa đối xứng <tspan font-weight="bold">AES-256-GCM</tspan></text>
  <text x="330" y="242" class="arch-desc">• 2 khóa phiên riêng biệt cho 2 chiều</text>
  <text x="330" y="262" class="arch-desc">• Thẻ xác thực GCM Tag 128-bit</text>
  <text x="330" y="282" class="arch-desc">• Monotonic Sequence chống Replay</text>
  <text x="330" y="302" class="arch-desc">• Đóng khung tiền tố độ dài 4-byte</text>
  <text x="330" y="322" class="arch-desc">• Gói tin JSON Envelope chuẩn hóa</text>
  <text x="330" y="342" class="arch-desc">• Cổng kiểm soát ngân sách bộ đệm</text>

  <!-- Mũi tên 2 chiều Client <-> Network <-> Server -->
  <path d="M 280 242 L 315 242" stroke="#3B82F6" stroke-width="3" fill="none" />
  <path d="M 535 242 L 570 242" stroke="#10B981" stroke-width="3" fill="none" />

  <!-- Cột 3: Server -->
  <rect x="570" y="55" width="245" height="375" rx="8" fill="#ECFDF5" stroke="#10B981" stroke-width="2" filter="url(#shadow3)" />
  <rect x="570" y="55" width="245" height="40" rx="8" fill="#D1FAE5" />
  <text x="692" y="80" text-anchor="middle" class="arch-title" fill="#065F46">SERVER DAEMON</text>

  <rect x="583" y="105" width="219" height="70" rx="6" fill="#FFFFFF" stroke="#A7F3D0" />
  <text x="692" y="125" text-anchor="middle" font-weight="bold" font-size="12" fill="#047857">Quản lý kết nối &amp; Điều phối</text>
  <text x="593" y="145" class="arch-desc">• Accept Loop &amp; Connection Context</text>
  <text x="593" y="162" class="arch-desc">• OperationDispatcher (Auth check)</text>

  <rect x="583" y="185" width="219" height="75" rx="6" fill="#FFFFFF" stroke="#A7F3D0" />
  <text x="692" y="205" text-anchor="middle" font-weight="bold" font-size="12" fill="#047857">ServerComputePool</text>
  <text x="593" y="225" class="arch-desc">• ThreadPoolExecutor + Bounded Queue</text>
  <text x="593" y="242" class="arch-desc">• Áp lực ngược (Backpressure) kiểm soát tải</text>

  <rect x="583" y="270" width="219" height="75" rx="6" fill="#FFFFFF" stroke="#A7F3D0" />
  <text x="692" y="290" text-anchor="middle" font-weight="bold" font-size="12" fill="#047857">Động cơ giải thuật (Algorithm Core)</text>
  <text x="593" y="310" class="arch-desc">• Dijkstra, A* Euclid Heuristic</text>
  <text x="593" y="327" class="arch-desc">• FCFS, SJF, Priority, RR, SRTF, MLFQ</text>

  <rect x="583" y="355" width="219" height="65" rx="6" fill="#FFFFFF" stroke="#A7F3D0" />
  <text x="692" y="375" text-anchor="middle" font-weight="bold" font-size="12" fill="#047857">Bảo mật &amp; PostgreSQL DB</text>
  <text x="593" y="393" class="arch-desc">• PBKDF2 600K vòng + Salt 16B</text>
  <text x="593" y="408" class="arch-desc">• HikariCP + Flyway Migrations (V1..V4)</text>

  <text x="425" y="455" text-anchor="middle" font-family="'Segoe UI', Arial" font-size="12" font-style="italic" fill="#4B5563">Hình 1.1: Sơ đồ kiến trúc tổng thể Client – Server qua mạng phân tán của hệ thống AlgoVisual</text>
</svg>'''

    with open(os.path.join(output_dir, "so_do_kien_truc_he_thong.svg"), "w", encoding="utf-8") as f:
        f.write(svg_arch)

    print("Successfully generated all SVG diagrams in:", output_dir)

if __name__ == '__main__':
    img_dir = r"d:\java\ltudm\doan\LapTrinhUngDungMang-master\LTUDM-Nhom5\Report\images"
    create_svg_diagrams(img_dir)
