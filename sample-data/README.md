# Thư viện dữ liệu mẫu (Sample Datasets)

Thư mục này chứa toàn bộ các bộ dữ liệu mẫu nạp vào hệ thống **AlgoVisual** (đều được lưu chuẩn **UTF-8 không BOM**). 

Hỗ trợ nạp trực tiếp trên giao diện Client: Chọn **Nhập dữ liệu** $\rightarrow$ **Từ file** $\rightarrow$ Chọn file $\rightarrow$ **Kiểm tra** $\rightarrow$ **Áp dụng & chạy**.

---

## 1. Dữ liệu Đồ thị có hướng — Directed Graph Datasets (10 Bộ × 3 Định dạng: JSON, XML, TXT)

Tất cả các file đồ thị (bao gồm cả bộ gốc `grp.*` và 10 bộ `graph-01` đến `graph-10`) đều được cấu hình mặc định là **Đồ thị có hướng (Directed Graph)**:
- File `.JSON` có sẵn trường `"mode": "Directed"`, giao diện Client sẽ tự động chuyển sang chế độ có hướng ngay khi nạp file.
- File `.xml` có thuộc tính `<graph mode="Directed">`.
- File `.txt` có chú thích định hướng `# Source, Destination (Directed)`.
- Mọi đồ thị đều đảm bảo: $\ge 10$ đỉnh, không có đỉnh tách rời (isolated), trọng số không âm, nguồn và đích hợp lệ, luôn tồn tại đường đi có hướng từ Nguồn đến Đích.

| Bộ dữ liệu | Mô tả mô hình đồ thị có hướng | Số đỉnh | Nguồn $\rightarrow$ Đích | Định dạng có sẵn |
| :--- | :--- | :---: | :---: | :--- |
| **graph-01** (hoặc `grp`) | Mạng dòng chảy phân tầng (Layered Flow Network) | 20 | A $\rightarrow$ T | `graph-01.JSON`, `graph-01.xml`, `graph-01.txt` |
| **graph-02** | Mô hình 2 cụm trung tâm vệ tinh (Dual-Hub Clustered) | 12 | S1 $\rightarrow$ S10 | `graph-02.JSON`, `graph-02.xml`, `graph-02.txt` |
| **graph-03** | Mạng lưới ô cờ $3 \times 4$ kèm đường chéo (Grid Lattice) | 12 | A1 $\rightarrow$ C4 | `graph-03.JSON`, `graph-03.xml`, `graph-03.txt` |
| **graph-04** | Đồ thị vòng tròn có hợp âm xuyên tâm (Chordable Ring) | 10 | N0 $\rightarrow$ N5 | `graph-04.JSON`, `graph-04.xml`, `graph-04.txt` |
| **graph-05** | Cây nhị phân mở rộng kèm cạnh ngang (Hierarchical Tree) | 15 | T01 $\rightarrow$ T15 | `graph-05.JSON`, `graph-05.xml`, `graph-05.txt` |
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
| **cpu-01** (hoặc `cpu`) | Chuẩn cơ bản đối sánh đa thuật toán (Baseline SGK) | 5 | `cpu-01.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-02** | Đồng loạt đến tại $t = 0$ (Khử biến số arrival time) | 5 | `cpu-02.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-03** | Khoảng lặng CPU tạo trạng thái rảnh rỗi (`IDLE` gaps) | 4 | `cpu-03.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-04** | Hiệu ứng đoàn tàu (Convoy Effect — $P1$ burst 25) | 5 | `cpu-04.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-05** | Chiếm quyền ưu tiên liên tiếp (Priority Preemption) | 6 | `cpu-05.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-06** | Đánh giá độ nhạy Time Quantum trong Round Robin ($q=2, 4, 8$) | 5 | `cpu-06.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-07** | Cắt ngắn liên hoàn trong Shortest Remaining Time First (SRTF) | 5 | `cpu-07.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-08** | Hiện tượng bỏ đói tài nguyên dài hạn (Starvation) | 7 | `cpu-08.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-09** | Tải hỗn hợp đa nhiệm thực tế (10 tiến trình kích cỡ đa dạng) | 10 | `cpu-09.JSON`, `.xml`, `.txt`, `.csv` |
| **cpu-10** | Hàng đợi phản hồi đa cấp (MLFQ $Q_0 \rightarrow Q_1 \rightarrow Q_2$ & Boost) | 6 | `cpu-10.JSON`, `.xml`, `.txt`, `.csv` |
