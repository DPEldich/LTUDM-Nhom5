# Thư viện dữ liệu mẫu (Sample Datasets)

Thư mục này chứa toàn bộ các bộ dữ liệu mẫu nạp vào hệ thống **AlgoVisual** (đều được lưu chuẩn **UTF-8 không BOM**).

Hỗ trợ nạp trực tiếp trên giao diện Client: Chọn **Nhập dữ liệu** $\rightarrow$ **Từ file** $\rightarrow$ Chọn file $\rightarrow$ **Kiểm tra** $\rightarrow$ **Áp dụng & chạy**.

Các file lập lịch nằm trong [`cpu/`](cpu/), các file đồ thị nằm trong [`graph/`](graph/). Mỗi nhóm giữ nguyên tên file và định dạng gốc. Bộ `cpu.*` gồm 6 tiến trình, là ví dụ bổ sung khác với `cpu-01.*`. Ba file `grp.*` trùng hoàn toàn với `graph-01.*` đã được chuyển vào `archive/backups/sample-aliases/` để thư mục demo không lặp dữ liệu.

---

## 1. Dữ liệu Đồ thị có hướng hỗn hợp thực tế — Directed Graph Datasets (10 Bộ × 3 Định dạng: JSON, XML, TXT)

Tất cả các bộ đồ thị (từ `graph-01` đến `graph-10`) đều được thiết kế theo mô hình **Đồ thị có hướng thực tế**:
1. **Đường 2 chiều có trọng số khác nhau:** Chiều xuôi và chiều ngược có chi phí/thời gian khác nhau (ví dụ: lên dốc vs xuống dốc, ngược gió vs xuôi gió: $A \xrightarrow{4} B$ và $B \xrightarrow{2} A$).
2. **Đường 2 chiều có trọng số bằng nhau:** Hai chiều đối xứng, bằng phẳng ($C \xrightarrow{3} D$ và $D \xrightarrow{3} C$).
3. **Đường 1 chiều:** Chỉ cho phép di chuyển một chiều duy nhất.

*Đặc tính kỹ thuật:* $\ge 10$ đỉnh, không có đỉnh tách rời, luôn có đường đi có hướng từ Nguồn đến Đích. File `.JSON` có sẵn trường `"mode": "Directed"` để giao diện Client tự động chuyển sang chế độ có hướng.

| Bộ dữ liệu | Mô tả mô hình đồ thị có hướng | Số đỉnh | Nguồn $\rightarrow$ Đích | Định dạng có sẵn |
| :--- | :--- | :---: | :---: | :--- |
| **graph-01** | Mạng dòng chảy phân tầng 20 đỉnh (Layered Flow Network) | 20 | A $\rightarrow$ T | `graph-01.JSON`, `graph-01.xml`, `graph-01.txt` |
| **graph-02** | Mô hình 2 cụm trung tâm vệ tinh (Dual-Hub Clustered) | 12 | S1 $\rightarrow$ S10 | `graph-02.JSON`, `graph-02.xml`, `graph-02.txt` |
| **graph-03** | Mạng lưới ô cờ $3 \times 4$ kèm đường chéo (Grid Lattice) | 12 | A1 $\rightarrow$ C4 | `graph-03.JSON`, `graph-03.xml`, `graph-03.txt` |
| **graph-04** | Đồ thị vòng tròn có hợp âm xuyên tâm (Chordable Ring) | 10 | N0 $\rightarrow$ N5 | `graph-04.JSON`, `graph-04.xml`, `graph-04.txt` |
| **graph-05** | Cây phân cấp nhị phân mở rộng (Hierarchical Tree) | 15 | T01 $\rightarrow$ T15 | `graph-05.JSON`, `graph-05.xml`, `graph-05.txt` |
| **graph-06** | Mạng đường trục cao tốc & gom địa phương (Highway Backbone) | 14 | L01 $\rightarrow$ L10 | `graph-06.JSON`, `graph-06.xml`, `graph-06.txt` |
| **graph-07** | Bẫy đường vòng đánh lừa heuristic (Deceptive Heuristic Trap) | 11 | H01 $\rightarrow$ H11 | `graph-07.JSON`, `graph-07.xml`, `graph-07.txt` |
| **graph-08** | Cầu nối thắt nút cổ chai giữa 2 thung lũng (Bridge Bottleneck) | 12 | W1 $\rightarrow$ E5 | `graph-08.JSON`, `graph-08.xml`, `graph-08.txt` |
| **graph-09** | Mạng lưới liên kết dày đặc (Dense Mesh Graph) | 10 | M01 $\rightarrow$ M10 | `graph-09.JSON`, `graph-09.xml`, `graph-09.txt` |
| **graph-10** | Mạng giao thông đô thị 16 giao lộ (City Transport Grid) | 16 | X01 $\rightarrow$ X16 | `graph-10.JSON`, `graph-10.xml`, `graph-10.txt` |

---

## 2. Dữ liệu Lập lịch CPU — CPU Datasets (10 Bộ × 4 Định dạng: JSON, XML, TXT, CSV)

Mỗi bộ dữ liệu gồm từ 4 đến 10 tiến trình với đầy đủ 4 trường `name`, `arrival`, `burst`, `priority`. Tương thích với tất cả các thuật toán: FCFS, SJF, SRTF, Priority (Preemptive/Non-preemptive), Round Robin và MLFQ.

| Bộ dữ liệu | Kịch bản / Mục tiêu kiểm nghiệm | Số tiến trình | Định dạng có sẵn |
| :--- | :--- | :---: | :--- |
| **cpu-01** | Chuẩn cơ bản đối sánh đa thuật toán (Baseline SGK) | 5 | `cpu-01.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-02** | Đồng loạt đến tại $t = 0$ (Khử biến số arrival time) | 5 | `cpu-02.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-03** | Khoảng lặng CPU tạo trạng thái rảnh rỗi (`IDLE` gaps) | 4 | `cpu-03.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-04** | Hiệu ứng đoàn tàu (Convoy Effect — $P1$ burst 25) | 5 | `cpu-04.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-05** | Chiếm quyền ưu tiên liên tiếp (Priority Preemption) | 6 | `cpu-05.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-06** | Đánh giá độ nhạy Time Quantum trong Round Robin ($q=2, 4, 8$) | 5 | `cpu-06.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-07** | Cắt ngắn liên hoàn trong Shortest Remaining Time First (SRTF) | 5 | `cpu-07.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-08** | Hiện tượng bỏ đói tài nguyên dài hạn (Starvation) | 7 | `cpu-08.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-09** | Tải hỗn hợp đa nhiệm thực tế (10 tiến trình kích cỡ đa dạng) | 10 | `cpu-09.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-10** | Hàng đợi phản hồi đa cấp (MLFQ $Q_0 \rightarrow Q_1 \rightarrow Q_2$ & Boost) | 6 | `cpu-10.JSON`, `.xml`, `.txt`, `.csv` |

---

## 3. Nạp và liên kết vào "Bộ dữ liệu" (Kho dữ liệu giải thuật trên giao diện)

Để hiển thị toàn bộ 20 bộ dữ liệu mẫu trong tab **Bộ dữ liệu** (Kho dữ liệu giải thuật) của ứng dụng với huy hiệu **`Hệ thống`**:

### Thực thi file SQL
Mở file [`data/samples/seed_sample_datasets.sql`](seed_sample_datasets.sql) và thực thi trong **pgAdmin**, **DBeaver** hoặc dòng lệnh `psql` từ thư mục gốc của dự án, sau khi hoàn tất migration:
```bash
psql -h 127.0.0.1 -U algovisual_app -d algovisual -f data/samples/seed_sample_datasets.sql
```

Script bổ sung các mẫu hệ thống còn thiếu trong một giao dịch. Mẫu đã có được nhận diện bằng loại và tên, giữ nguyên ID, nội dung, lượt nạp và lượt sao. Có thể chạy lại script sau khi cập nhật mã nguồn. Để dùng kho chung trên máy chủ mới, chạy script sau migration rồi đăng nhập, mở **Bộ dữ liệu**, chọn mẫu GRAPH hoặc CPU và bấm **Nạp**.

### Cơ chế hoạt động trong hệ thống
- Các bộ dữ liệu được lưu vào bảng `datasets` với `owner_id = NULL` và `visibility = 'PUBLIC'`.
- Khi người dùng (kể cả tài khoản Demo hay tài khoản cá nhân) truy cập tab **Bộ dữ liệu**, hệ thống tự động nhận diện `isSystemSeed() = true` và hiển thị badge **Hệ thống**.
- Người dùng có thể bấm **Xem trước**, **Nạp** trực tiếp vào không gian làm việc (Graph / CPU) để chạy thuật toán hoặc bấm **Nhân bản** để tạo bản sao riêng.
