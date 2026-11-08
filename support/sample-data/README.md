# File mẫu nạp dữ liệu

Các file được lưu UTF-8 không BOM. Trong màn hình GRP hoặc CPU, mở nhập dữ liệu, chọn **Từ file**, chọn file rồi **Kiểm tra** và **Áp dụng** (hoặc **Áp dụng & chạy**). Chương trình cần kết nối máy chủ để kiểm tra dữ liệu.

| Chức năng | File nạp được |
| --- | --- |
| GRP | `grp.JSON`, `grp.xml`, `grp.txt` (Plaintext) |
| CPU | `cpu.JSON`, `cpu.xml`, `cpu.txt` (Plaintext), `cpu.csv` |

CPU hỗ trợ XML có phần tử gốc `<cpu>`, bên trong là `<processes>` chứa các phần tử `<process name="P1" arrival="0" burst="8" priority="3" />`. Có thể nạp trực tiếp `cpu.xml`. Cần biên dịch và khởi động lại client sau khi cập nhật mã nguồn.

## GRP

Ba file có cùng đồ thị lấy từ `test.JSON`: 20 đỉnh A–T, 38 cạnh với trọng số nguyên dương, không có đỉnh tách rời hoặc cạnh trùng. Dùng Dijkstra hoặc A*, đồ thị có hướng (Directed) hoặc vô hướng (Undirected).

- `grp.JSON` có `source: "A"` và `destination: "T"`; khi nạp file, giao diện tự cập nhật nguồn và đích.
- `grp.xml` và `grp.txt`: sau khi nạp, đặt **Nguồn = A**, **Đích = T** rồi bấm **Kiểm tra hợp lệ**. Chương trình hiện giữ nguồn/đích trên giao diện khi nạp hai định dạng này.

Nếu dùng bản mẫu cũ chỉ có các đỉnh A–L, đặt **Đích = L**; đích T không tồn tại trong bản cũ nên sẽ báo không hợp lệ.

## CPU

Các file có cùng 6 tiến trình, đủ bốn trường `name`, `arrival`, `burst`, `priority`. Dùng được với FCFS, SJF, SRTF, Priority, RR và MLFQ.

- RR: đặt Quantum = **3**.
- Priority: chọn **Lower number = higher priority** (số nhỏ ưu tiên cao).
- MLFQ: đặt Q0 = **2**, Q1 = **4**, Q2 = **8**, chu kỳ Boost = **20**.

Thuật toán và tham số lập lịch được chọn trong giao diện, không nằm trong file dữ liệu.
