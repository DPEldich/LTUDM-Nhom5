# Mô tả cơ sở dữ liệu AlgoVisual

PostgreSQL gồm 7 bảng. Dưới đây chỉ liệt kê các cột và ràng buộc chính.

**Quy ước:** PK = khóa chính; FK = khóa ngoại; UNIQUE = duy nhất. Các cột được liệt kê đều `NOT NULL`, trừ khi ghi `NULL`. Mọi FK đều có `ON DELETE CASCADE`. `TIMESTAMPTZ` là kiểu thời gian có múi giờ.

## 1. `users` — Tài khoản người dùng

| Cột | Kiểu dữ liệu | Ràng buộc chính | Ý nghĩa |
| --- | --- | --- | --- |
| `id` | UUID | PK, tự sinh | Mã người dùng. |
| `username` | VARCHAR(32) | UNIQUE không phân biệt hoa/thường; 3–32 ký tự, chỉ gồm chữ ASCII, số và `._-` | Tên đăng nhập. |
| `password_hash` | VARCHAR(128) | Không rỗng | Giá trị băm mật khẩu. |
| `password_salt` | VARCHAR(64) | Không rỗng | Salt dùng khi băm mật khẩu. |
| `password_algo` | VARCHAR(32) | Mặc định `PBKDF2WithHmacSHA256` | Thuật toán băm. |
| `password_iterations` | INT | > 0; mặc định 600000 | Số vòng lặp băm. |
| `full_name` | VARCHAR(100) | Không chỉ chứa khoảng trắng | Họ tên hiển thị. |
| `email` | VARCHAR(255) | NULL; không có UNIQUE | Email liên kết để nhận OTP. |

## 2. `datasets` — Bộ dữ liệu Graph/CPU

| Cột | Kiểu dữ liệu | Ràng buộc chính | Ý nghĩa |
| --- | --- | --- | --- |
| `id` | UUID | PK, tự sinh | Mã bộ dữ liệu. |
| `owner_id` | UUID | FK → `users.id`; NULL | Chủ sở hữu; NULL dành cho dữ liệu hệ thống. |
| `type` | VARCHAR(10) | CHECK: `GRAPH`, `CPU` | Loại bài toán. |
| `title` | VARCHAR(100) | Không chỉ chứa khoảng trắng | Tên bộ dữ liệu. |
| `visibility` | VARCHAR(10) | CHECK: `PRIVATE`, `PUBLIC`; mặc định `PRIVATE` | Phạm vi chia sẻ. |
| `canonical_data` | JSONB | Bắt buộc có dữ liệu | Nội dung đồ thị hoặc danh sách tiến trình. |
| `config_metadata` | JSONB | Mặc định `{}` | Cấu hình thuật toán đi kèm. |
| `version` | INT | > 0; mặc định 1 | Phiên bản để phát hiện cập nhật xung đột. |
| `usage_count` | BIGINT | ≥ 0; mặc định 0 | Tổng lượt nạp bộ dữ liệu. |

## 3. `dataset_load_events` — Lịch sử nạp dữ liệu

| Cột | Kiểu dữ liệu | Ràng buộc chính | Ý nghĩa |
| --- | --- | --- | --- |
| `id` | UUID | PK, tự sinh | Mã sự kiện nạp. |
| `dataset_id` | UUID | FK → `datasets.id` | Bộ dữ liệu được nạp. |
| `user_id` | UUID | FK → `users.id` | Người thực hiện. |
| `idempotency_key` | VARCHAR(64) | Dài 1–64 ký tự | Mã nhận diện thao tác, dùng chống ghi lặp. |
| `loaded_at` | TIMESTAMPTZ | Mặc định thời điểm hiện tại | Thời điểm nạp. |

**UNIQUE (`dataset_id`, `user_id`, `idempotency_key`):** gửi lại cùng thao tác không tạo thêm sự kiện.

## 4. `dataset_stars` — Đánh dấu yêu thích

| Cột | Kiểu dữ liệu | Ràng buộc chính | Ý nghĩa |
| --- | --- | --- | --- |
| `dataset_id` | UUID | Thuộc PK ghép; FK → `datasets.id` | Bộ dữ liệu được đánh dấu. |
| `user_id` | UUID | Thuộc PK ghép; FK → `users.id` | Người đánh dấu. |
| `created_at` | TIMESTAMPTZ | Mặc định thời điểm hiện tại | Thời điểm đánh dấu. |

**PK (`dataset_id`, `user_id`):** mỗi người chỉ có một Star trên mỗi bộ dữ liệu.

## 5. `idempotency_records` — Chống xử lý yêu cầu lặp

| Cột | Kiểu dữ liệu | Ràng buộc chính | Ý nghĩa |
| --- | --- | --- | --- |
| `id` | UUID | PK, tự sinh | Mã bản ghi. |
| `user_id` | UUID | FK → `users.id` | Tài khoản gửi yêu cầu. |
| `operation` | VARCHAR(32) | Dài 1–32 ký tự | Tên thao tác nghiệp vụ. |
| `idempotency_key` | VARCHAR(64) | Dài 1–64 ký tự | Mã nhận diện yêu cầu. |
| `payload_digest` | VARCHAR(64) | Đúng 64 ký tự | SHA-256 của nội dung đã chuẩn hóa, phát hiện đổi nội dung khi dùng lại khóa. |
| `response_payload` | JSONB | Bắt buộc có dữ liệu | Phản hồi đã lưu để trả lại khi gửi lặp. |
| `status_code` | VARCHAR(32) | Bắt buộc | Mã trạng thái kết quả. |
| `expires_at` | TIMESTAMPTZ | Bắt buộc | Thời điểm hết hạn bản ghi chống lặp. |

**UNIQUE (`user_id`, `operation`, `idempotency_key`):** một khóa chỉ nhận diện một yêu cầu trong cùng tài khoản và thao tác.

## 6. `account_usages` — Thống kê lượt chạy thuật toán

| Cột | Kiểu dữ liệu | Ràng buộc chính | Ý nghĩa |
| --- | --- | --- | --- |
| `user_id` | UUID | Thuộc PK ghép; FK → `users.id` | Tài khoản thực hiện. |
| `run_id` | UUID | Thuộc PK ghép | Mã lần chạy, dùng tránh đếm trùng. |
| `algorithm_type` | VARCHAR(20) | Không có CHECK miền giá trị | Nhóm bài toán; ứng dụng ghi `GRAPH` hoặc `CPU`. |
| `completed_at` | TIMESTAMPTZ | Mặc định thời điểm hiện tại | Thời điểm hoàn tất, phục vụ thống kê theo ngày. |

**PK (`user_id`, `run_id`):** mỗi lần chạy chỉ được tính một lần cho tài khoản. `run_id` không phải FK.

## 7. `migration_history` — Lịch sử cập nhật lược đồ

| Cột | Kiểu dữ liệu | Ràng buộc chính | Ý nghĩa |
| --- | --- | --- | --- |
| `version` | VARCHAR(50) | PK | Phiên bản migration. |
| `script` | VARCHAR(1000) | Bắt buộc | Tên hoặc đường dẫn script đã chạy. |
| `checksum` | VARCHAR(64) | Bắt buộc | Mã kiểm tra để phát hiện script bị sửa. |
| `success` | BOOLEAN | Bắt buộc | Trạng thái thực thi thành công hay thất bại. |

Bảng kỹ thuật độc lập, không có FK đến các bảng nghiệp vụ.
