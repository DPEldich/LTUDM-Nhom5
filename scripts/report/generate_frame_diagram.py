import os
import subprocess

def generate_frame_diagram():
    img_dir = r"d:\java\ltudm\doan\LapTrinhUngDungMang-master\LTUDM-Nhom5\scripts\report\images"
    os.makedirs(img_dir, exist_ok=True)
    svg_path = os.path.join(img_dir, "khung_tin_nhi_phan_chi_tiet.svg")
    png_path = os.path.join(img_dir, "khung_tin_nhi_phan_chi_tiet.png")

    svg_content = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 950 490" width="950" height="490">
  <defs>
    <style>
      .title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 16px; font-weight: bold; fill: #1E1B4B; }
      .field-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 13.5px; font-weight: bold; }
      .field-sub { font-family: 'Consolas', monospace; font-size: 12px; font-weight: bold; }
      .field-desc { font-family: 'Segoe UI', Arial, sans-serif; font-size: 11.5px; fill: #4B5563; }
    </style>
    <filter id="shadow" x="-2%" y="-3%" width="104%" height="108%" filterUnits="userSpaceOnUse">
      <feDropShadow dx="1" dy="2" stdDeviation="2" flood-color="#000" flood-opacity="0.08" />
    </filter>
  </defs>

  <rect width="950" height="490" fill="#FFFFFF" rx="12" />

  <!-- Tiêu đề sơ đồ -->
  <text x="475" y="32" text-anchor="middle" class="title">QUY CÁCH ĐÓNG KHUNG GÓI TIN NHỊ PHÂN TRÊN ĐƯỜNG TRUYỀN TCP</text>

  <!-- Khung bao ngoài -->
  <rect x="30" y="50" width="890" height="415" rx="10" fill="#F8FAFC" stroke="#CBD5E1" stroke-width="1.5" />

  <!-- HÀNG 1: 4 BYTES LENGTH -->
  <g filter="url(#shadow)">
    <rect x="50" y="70" width="850" height="65" rx="8" fill="#FEF3C7" stroke="#D97706" stroke-width="2" />
    <text x="475" y="96" text-anchor="middle" class="field-title" fill="#92400E">4 Bytes Big-Endian Length</text>
    <text x="475" y="118" text-anchor="middle" class="field-desc" fill="#78350F">Tổng độ dài toàn bộ gói tin (không bao gồm chính 4 byte này) • Xác định ranh giới gói dứt khoát</text>
  </g>

  <!-- HÀNG 2: 5 CỘT HEADER -->
  <!-- Col 1: Magic -->
  <g filter="url(#shadow)">
    <rect x="50" y="145" width="150" height="105" rx="6" fill="#EEF2FF" stroke="#6366F1" stroke-width="1.5" />
    <text x="125" y="172" text-anchor="middle" class="field-title" fill="#3730A3">Magic Number</text>
    <text x="125" y="192" text-anchor="middle" class="field-sub" fill="#4338CA">2 Bytes (0x41 0x56)</text>
    <text x="125" y="215" text-anchor="middle" class="field-desc">Mã nhận diện: &quot;AV&quot;</text>
    <text x="125" y="233" text-anchor="middle" class="field-desc">AlgoVisual Protocol</text>
  </g>

  <!-- Col 2: Version -->
  <g filter="url(#shadow)">
    <rect x="210" y="145" width="120" height="105" rx="6" fill="#EEF2FF" stroke="#6366F1" stroke-width="1.5" />
    <text x="270" y="172" text-anchor="middle" class="field-title" fill="#3730A3">Version</text>
    <text x="270" y="192" text-anchor="middle" class="field-sub" fill="#4338CA">1 Byte</text>
    <text x="270" y="222" text-anchor="middle" class="field-desc">Phiên bản: 0x01</text>
  </g>

  <!-- Col 3: Command ID -->
  <g filter="url(#shadow)">
    <rect x="340" y="145" width="170" height="105" rx="6" fill="#EEF2FF" stroke="#6366F1" stroke-width="1.5" />
    <text x="425" y="172" text-anchor="middle" class="field-title" fill="#3730A3">Command ID</text>
    <text x="425" y="192" text-anchor="middle" class="field-sub" fill="#4338CA">2 Bytes</text>
    <text x="425" y="215" text-anchor="middle" class="field-desc">Mã định danh chức năng</text>
    <text x="425" y="233" text-anchor="middle" class="field-desc">(LOGIN, RUN, DATA...)</text>
  </g>

  <!-- Col 4: Request ID -->
  <g filter="url(#shadow)">
    <rect x="520" y="145" width="200" height="105" rx="6" fill="#EEF2FF" stroke="#6366F1" stroke-width="1.5" />
    <text x="620" y="172" text-anchor="middle" class="field-title" fill="#3730A3">Request ID</text>
    <text x="620" y="192" text-anchor="middle" class="field-sub" fill="#4338CA">8 Bytes (int64)</text>
    <text x="620" y="215" text-anchor="middle" class="field-desc">UUID 64-bit duy nhất</text>
    <text x="620" y="233" text-anchor="middle" class="field-desc">Chống tấn công lặp gói tin</text>
  </g>

  <!-- Col 5: Timestamp -->
  <g filter="url(#shadow)">
    <rect x="730" y="145" width="170" height="105" rx="6" fill="#EEF2FF" stroke="#6366F1" stroke-width="1.5" />
    <text x="815" y="172" text-anchor="middle" class="field-title" fill="#3730A3">Timestamp</text>
    <text x="815" y="192" text-anchor="middle" class="field-sub" fill="#4338CA">8 Bytes (int64)</text>
    <text x="815" y="215" text-anchor="middle" class="field-desc">Epoch mili-giây</text>
    <text x="815" y="233" text-anchor="middle" class="field-desc">Kiểm soát trượt thời gian 30s</text>
  </g>

  <!-- HÀNG 3: FLAGS -->
  <g filter="url(#shadow)">
    <rect x="50" y="260" width="850" height="55" rx="6" fill="#E0E7FF" stroke="#4F46E5" stroke-width="1.5" />
    <text x="70" y="293" class="field-title" fill="#312E81">Flags (8 Bytes):</text>
    <text x=\"190\" y=\"293\" class=\"field-desc\" font-size=\"12px\">Bitmask điều khiển: [Bit 0: GZIP nén dữ liệu] &bull; [Bit 1: Khung cuối (EOF)] &bull; [Bit 2: Yêu cầu ACK xác nhận]</text>
  </g>

  <!-- HÀNG 4: PAYLOAD VÀ AUTH TAG -->
  <!-- Col 1: Encrypted Payload -->
  <g filter="url(#shadow)">
    <rect x="50" y="325" width="620" height="120" rx="8" fill="#FAF5FF" stroke="#A855F7" stroke-width="2" />
    <text x="360" y="352" text-anchor="middle" class="field-title" fill="#6B21A8">Encrypted Payload (Kích thước biến thiên N Bytes)</text>
    <text x="360" y="374" text-anchor="middle" class="field-sub" fill="#7E22CE">Mã hóa đối xứng AES-256-GCM (Nonce / IV: 12 Bytes ngẫu nhiên)</text>
    <text x="360" y="398" text-anchor="middle" class="field-desc">Nội dung JSON được nén UTF-8 chứa DTO truyền tải (User, Dataset, Algorithm Trace)</text>
    <text x="360" y="418" text-anchor="middle" class="field-desc">Bảo vệ bí mật dữ liệu tuyệt đối trước nguy cơ nghe lén trên đường truyền mạng</text>
  </g>

  <!-- Col 2: Auth Tag GCM -->
  <g filter="url(#shadow)">
    <rect x="680" y="325" width="220" height="120" rx="8" fill="#ECFDF5" stroke="#10B981" stroke-width="2" />
    <text x="790" y="352" text-anchor="middle" class="field-title" fill="#065F46">Auth Tag GCM</text>
    <text x="790" y="374" text-anchor="middle" class="field-sub" fill="#047857">16 Bytes (128-bit MAC)</text>
    <text x="790" y="398" text-anchor="middle" class="field-desc">Kiểm tra tính toàn vẹn</text>
    <text x="790" y="418" text-anchor="middle" class="field-desc">Chống sửa đổi bit / giả mạo</text>
  </g>

</svg>"""

    with open(svg_path, "w", encoding="utf-8") as f:
        f.write(svg_content)
    print(f"Generated SVG: {svg_path}")

    # Edge headless
    edge_bin = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
    temp_html = svg_path + ".html"
    with open(temp_html, "w", encoding="utf-8") as f:
        f.write(f'<!DOCTYPE html><html><body style="margin:0;display:flex;align-items:center;justify-content:center;background:#fff;">{svg_content}</body></html>')

    cmd = [edge_bin, "--headless", "--disable-gpu", f"--screenshot={png_path}", "--window-size=950,490", temp_html]
    res = subprocess.run(cmd, capture_output=True, text=True, timeout=15)
    if os.path.exists(temp_html):
        os.remove(temp_html)

    if os.path.exists(png_path) and os.path.getsize(png_path) > 0:
        print(f"Generated PNG: {png_path} ({os.path.getsize(png_path)} bytes)")

if __name__ == "__main__":
    generate_frame_diagram()
