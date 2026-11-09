# AlgoVisual — Ôn vấn đáp A2, A3, A4 môn Lập trình ứng dụng Mạng

Tài liệu này dùng để học cơ chế của đồ án, tập trả lời bằng lời của mình và chuẩn bị demo trực tiếp. Mỗi phần có tiêu chí chấm, giải thích theo luồng chạy, câu hỏi của giảng viên và câu trả lời mẫu. Các số liệu cấu hình bên dưới là giá trị mặc định. Các tình huống demo ghi **kết quả mong đợi** để đối chiếu khi chạy.

## 1. Mở đầu trong 30 giây

> Thưa thầy/cô, AlgoVisual là ứng dụng JavaFX để trực quan hóa thuật toán đồ thị và lập lịch CPU. Client giao tiếp với server Java qua TCP Socket. Server kiểm tra yêu cầu, xác thực người dùng, tính toán hoặc truy cập PostgreSQL rồi trả kết quả để client hiển thị. Em sẽ lấy thao tác nạp một bộ dữ liệu làm ví dụ. A2 giải thích cách yêu cầu tới đúng nơi và được xử lý khi nhiều client cùng kết nối. A3 giải thích cách bảo vệ đường truyền và kiểm tra quyền. A4 giải thích cách ghi nhận một lượt nạp nhất quán trong cơ sở dữ liệu.

### Một yêu cầu đi qua hệ thống như thế nào?

```text
Client JavaFX → luồng nền → TCP Socket → server Java
                                         ├─ engine Graph/CPU nếu cần tính toán
                                         └─ JDBC / HikariCP → PostgreSQL nếu cần đọc hoặc ghi
Client JavaFX ← phản hồi RPC mã hóa ← server Java
```

Ví dụ xuyên suốt là `DATASET_LOAD`. Người dùng kết nối và đăng nhập, sau đó chọn nạp một dataset mà mình có quyền truy cập. Server đọc yêu cầu từ socket, xác thực khung mã hóa, kiểm tra schema và lấy danh tính từ phiên. PostgreSQL lưu sự kiện nạp và tăng bộ đếm lượt sử dụng. Server trả dữ liệu để client mở workspace. Nếu phản hồi mất sau khi DB đã commit, ứng dụng cần phân biệt **thao tác đã thực hiện ở server** với **kết quả mà client đã nhận**.

## 2. A2 — Kỹ thuật mạng (2,0 điểm)

**Giảng viên chấm gì?** Mức Xuất sắc yêu cầu giao thức Java Socket rõ ràng, nhất quán, có ranh giới bản tin và mã lỗi. Server phục vụ đồng thời nhiều client, bảo vệ dữ liệu dùng chung và xử lý client rời đột ngột. Cập nhật tức thời và truyền file, ảnh hoặc dữ liệu lớn được đối chiếu khi đề tài có yêu cầu. Mức Tốt còn lỗi nhỏ ở tình huống ít gặp. Mức Đạt có trao đổi và phục vụ nhiều client nhưng giao thức hoặc đồng bộ còn thiếu ổn định. Mức Chưa đạt gồm các trường hợp chỉ phục vụ được một client, kết nối không ổn định hoặc giao tiếp sai yêu cầu Java Socket.

### A2.1 — TCP truyền byte, giao thức tự chia bản tin

TCP giữ thứ tự byte trên kết nối. Một lần `read()` có thể nhận một phần bản tin, còn nhiều bản tin có thể đến liền nhau. AlgoVisual đặt **tiền tố 4 byte big-endian** chứa độ dài thân khung. `FrameReader` đọc đủ 4 byte, kiểm tra độ dài dương và nằm trong giới hạn, sau đó mới cấp phát và đọc lặp cho đủ số byte của thân. Byte kế tiếp thuộc khung sau. EOF ở ranh giới là kết thúc luồng đọc. EOF giữa tiền tố hoặc thân nghĩa là khung bị cắt và bị từ chối.

```text
[Độ dài thân: 4 byte] [Header AAD: 29 byte] [Ciphertext: N byte] [Tag GCM: 16 byte]
                      |------------------------- thân khung: 45 + N byte ------------------|
```

Ví dụ sau bắt tay, nếu phần JSON UTF-8 trước mã hóa dài 100 byte thì ciphertext dài 100 byte, thân dài 145 byte và toàn khung dài 149 byte. Trần **thân khung** là 32 KiB khi bắt tay, 4 MiB cho yêu cầu và 16 MiB cho phản hồi. Giới hạn JSON nghiệp vụ phải chừa 45 byte overhead cho header và tag. Có giới hạn 2 MiB riêng cho file nhập cục bộ tại client. Dữ liệu nghiệp vụ qua TCP dưới dạng JSON trong khung, ví dụ nội dung dataset hoặc trace mô phỏng. Xuất PNG ở client là chức năng cục bộ. Việc nạp dataset qua RPC cho thấy client nhận bản ghi từ server khi yêu cầu. Tài liệu mô tả luồng request–response, chưa có bằng chứng server chủ động đẩy cập nhật tới mọi client.

### A2.2 — Lệnh, định dạng và mã lỗi

Client tạo JSON UTF-8. Request có `version`, `requestId` (UUID), `operation`, `payload`. Response có `version`, `requestId`, `ok`, `data`, `error`. Khi nhận response, client đối chiếu `requestId` và giải mã `data` theo operation đang chờ. Response envelope không có trường `operation`. Dưới đây là **JSON minh họa trước mã hóa**. Hai UUID và khóa là giá trị mẫu.

```json
{
  "version": 1,
  "requestId": "11111111-1111-4111-8111-111111111111",
  "operation": "DATASET_LOAD",
  "payload": {
    "datasetId": "22222222-2222-4222-8222-222222222222",
    "idempotencyKey": "demo-load-001"
  }
}
```

| Nhóm | Lệnh trong `OperationType` của repo hiện tại |
| --- | --- |
| Kiểm tra kết nối | `PING` |
| Tài khoản | `AUTH_REGISTER`, `AUTH_LOGIN`, `AUTH_ME`, `AUTH_LOGOUT`, `PROFILE_UPDATE`, `PASSWORD_CHANGE`, `PASSWORD_VERIFY` |
| Thuật toán | `GRAPH_VALIDATE`, `CPU_VALIDATE`, `GRAPH_SOLVE`, `CPU_SCHEDULE`, `CPU_COMPARE`, `GRAPH_TRACE`, `CPU_TRACE` |
| Dataset | `DATASET_LIST`, `DATASET_GET`, `DATASET_LOAD`, `DATASET_CREATE`, `DATASET_UPDATE`, `DATASET_DELETE`, `DATASET_SET_VISIBILITY` |
| Email và OTP | `EMAIL_LINK_SEND`, `EMAIL_LINK_VERIFY`, `PASSWORD_CHANGE_OTP_SEND`, `PASSWORD_CHANGE_OTP_VERIFY` |

Mã nguồn hiện có **26 lệnh**, gồm bốn lệnh email và OTP bổ sung so với con số 22 trong HTML. Khi demo, tập trung vào `PING`, `AUTH_LOGIN`, `AUTH_ME`, `DATASET_LOAD` và `DATASET_UPDATE`.

Lỗi có `code`, `message`, `details`, `retryable`. Client dựa vào `code` để xử lý. Các mã dễ gặp khi vấn đáp:

| Tình huống | Hành vi |
| --- | --- |
| JSON sai hợp đồng nhưng còn nhận diện được UUID yêu cầu đáng tin cậy | Trả lỗi có cùng `requestId`, ví dụ `BAD_REQUEST`, `UNSUPPORTED_VERSION` hoặc `UNKNOWN_OPERATION` tùy lỗi |
| Đúng schema nhưng đầu vào vi phạm nghiệp vụ | Ví dụ `GRAPH_SOLVE` với dữ liệu đồ thị không hợp lệ trả `VALIDATION_FAILED` |
| Chưa đăng nhập hoặc không đủ quyền | `UNAUTHENTICATED` hoặc `FORBIDDEN` tùy trường hợp |
| Sửa dataset bằng phiên bản đã cũ | `CONFLICT`. Nạp bản mới rồi quyết định cách sửa tiếp |
| Hàng đợi đầy, hết hạn xử lý hoặc DB không sẵn sàng | `SERVER_BUSY`, `TIMEOUT`, `DATABASE_UNAVAILABLE`. `retryable` gợi ý rằng thử lại có thể có ích |
| Khung sai độ dài, sai tag GCM hoặc không xác định được `requestId` đáng tin cậy từ JSON lỗi | Đóng kết nối liên quan |

### A2.3 — Nhiều client cùng chạy và chia sẻ dữ liệu

- **Tiếp nhận và I/O.** Acceptor nhận socket, giữ chỗ và chuyển cho luồng I/O. Từng kết nối có `ConnectionContext` chứa trạng thái riêng. Mặc định server nhận tối đa **8 kết nối**, kể cả đang bắt tay. Hết chỗ thì socket mới bị đóng.
- **Tính toán.** I/O đọc, giải mã và kiểm tra hợp đồng trước khi chuyển công việc sang pool xử lý. Mặc định **4 worker, hàng đợi 16 tác vụ**. Một client đang chờ nhập liệu vẫn giữ socket nhưng chưa chiếm compute worker. Worker có thể gửi phản hồi thông thường với giới hạn thời gian ghi. Nhánh watchdog chuyển việc gửi `TIMEOUT` sang executor phản hồi để luồng hẹn giờ tiếp tục theo dõi các deadline khác.
- **Tuần tự theo kết nối.** Một socket có tối đa một RPC đang xử lý. Hai socket khác nhau vẫn có thể xử lý song song. Ví dụ A chạy thuật toán, B gửi `PING` và C gửi một yêu cầu sai. Khi pool còn năng lực, B vẫn nhận phản hồi và lỗi của C được xử lý trong phạm vi của C.
- **Đồng bộ bộ nhớ.** `ConnectionRegistry` dùng `ConcurrentHashMap` quản lý phiên và bộ đếm nguyên tử để giữ chỗ. `RequestLifecycle` phân quyền gửi phản hồi kết thúc giữa worker và watchdog. Kênh dùng khóa gửi để bảo vệ bước tăng sequence, mã hóa và ghi byte cùng nhau. Quyền gửi tối đa một phản hồi kết thúc vẫn phụ thuộc vào kết nối còn truyền được dữ liệu.
- **Đồng bộ dữ liệu lưu.** Nếu hai phiên của cùng chủ sở hữu cùng đọc dataset phiên bản 5, một phiên lưu trước sẽ đưa bản ghi lên 6. Câu `UPDATE` của phiên còn lại kiểm tra `WHERE id = ? AND version = ?` ngay tại DB và thất bại với `CONFLICT`. Phần A4 giải thích thêm transaction và chống ghi lặp.

### A2.4 — Client rời đột ngột

Khi ứng dụng bên kia đóng socket, server có thể đọc được EOF hoặc gặp lỗi I/O. Mất mạng im lặng có thể chỉ được phát hiện khi I/O lỗi hoặc hết thời gian chờ. Server có giới hạn bắt tay **5 giây**, deadline tính toán **10 giây** gồm thời gian chờ compute queue, ngân sách request/ghi phía server **30 giây** theo từng cơ chế và timeout đọc socket lúc chờ dữ liệu **10 phút**. `PING` là RPC kiểm tra phản hồi khi được gọi. Các mốc này mô tả từng giai đoạn, vì vậy cần nêu đúng timeout đang xảy ra.

Khi vòng đọc kết thúc, `ServerConnectionHandler` yêu cầu hủy công việc, đóng kênh/socket, gỡ phiên và trả chỗ. `Future.cancel(true)` gửi tín hiệu interrupt để worker phối hợp dừng. Nếu giao dịch đã commit, thay đổi vẫn còn trong PostgreSQL. Khi kết nối lại, client cần bắt tay mới và đăng nhập lại để sử dụng thao tác có bảo vệ.

### Vấn đáp A2

**GV — Vì sao gọi `read()` một lần không đủ? Nếu hai khung đi liền nhau thì sao?**  
**Em —** TCP giao luồng byte. Em đọc đủ 4 byte độ dài, kiểm tra giới hạn rồi đọc đúng số byte thân. Nếu hai khung đến cùng nhau, lần đọc thân chỉ tiêu thụ byte của khung thứ nhất. Bốn byte sau là tiền tố của khung thứ hai. Nếu thân bị cắt giữa chừng, server bỏ khung và đóng kết nối đó.

**GV — Một RPC mỗi socket thì sao gọi là server đa luồng?**  
**Em —** Giới hạn một RPC áp dụng riêng từng socket. Nhiều socket có ngữ cảnh I/O riêng và dùng chung pool có nhiều worker. Khi còn worker, client B có thể nhận `PING` trong lúc client A đang chạy tác vụ. Khi hết năng lực, server giới hạn chỗ hoặc trả `SERVER_BUSY` tùy giai đoạn.

**GV — Worker vừa xong thì watchdog báo hết hạn. Client có nhận hai kết quả không?**  
**Em —** Hai nhánh tranh quyền qua `RequestLifecycle.tryBeginTerminalResponse()`. Chỉ nhánh thắng được quyền gửi kết quả cuối. Nếu socket hỏng trong lúc gửi, client vẫn có thể không nhận được phản hồi.

**GV — Rút mạng thì server biết ngay và giải phóng phiên ngay chứ?**  
**Em —** Server dọn phiên khi thấy EOF, lỗi I/O hoặc timeout. Nếu mất mạng im lặng, có thể mất thời gian để phát hiện. `PING` chỉ có tác dụng khi được gọi. Sau khi phát hiện, server hủy công việc theo cơ chế interrupt, đóng socket, gỡ phiên và trả chỗ.

**GV — Có cập nhật tức thời giữa các máy hoặc truyền ảnh qua socket không?**  
**Em —** Demo của em là client gửi RPC rồi server trả dữ liệu hoặc trace để client hiển thị. Với dataset dùng chung, client lấy bản mới khi gọi lại. PNG được xuất cục bộ ở client. Nếu đề tài yêu cầu server push hoặc truyền file/ảnh qua mạng, các yêu cầu đó cần bằng chứng riêng.

## 3. A3 — Bảo mật (1,0 điểm)

**Giảng viên chấm gì?** Mức Xuất sắc yêu cầu trao khóa bất đối xứng, khóa phiên riêng mỗi client, mã hóa dữ liệu sau trao khóa, băm mật khẩu có salt và xử lý đầu vào sai mà server tiếp tục chạy. Mức Tốt còn thiếu sót nhỏ như bỏ sót loại bản tin hoặc salt. Mức Đạt có mã hóa nhưng mô hình lai chưa đúng hoặc kiểm tra đầu vào sơ sài. Mức Chưa đạt gồm không mã hóa hoặc lưu mật khẩu rõ. Nếu nhóm đưa mật khẩu CSDL, khóa riêng hoặc API key lên GitHub, tiêu chí A3 tối đa ở mức Đạt.

### A3.1 — Bắt tay và mã hóa lai

1. **`SERVER_HELLO`.** Sau khi mở TCP, server gửi phiên bản, `sessionId`, số ngẫu nhiên và khóa công khai RSA. Client tính dấu vân tay SHA-256 của khóa công khai và so với pin đã nhận qua nguồn tin cậy. Sai pin thì dừng bắt tay.
2. **`CLIENT_KEY_EXCHANGE`.** Client sinh hai khóa AES-256 bằng bộ sinh ngẫu nhiên mật mã, mỗi chiều truyền một khóa, kèm tiền tố nonce tương ứng. Client mã hóa vật liệu phiên bằng **RSA-3072 OAEP với SHA-256/MGF1-SHA256**. Server dùng khóa RSA riêng để mở và kiểm tra vật liệu đó. Lần kết nối mới sinh khóa mới, kể cả cùng tài khoản.
3. **`SERVER_FINISHED` → `CLIENT_ACK`.** Hai chiều xác nhận qua AES-GCM với sequence 0. HMAC gắn xác nhận với transcript, tức bản ghi các byte đã trao đổi trong bắt tay. Khi xác nhận hoàn tất, RPC bắt đầu với sequence 1 theo mỗi chiều.
4. **Trao đổi nghiệp vụ.** Request và response, kể cả đăng nhập, lỗi và đăng xuất, đi trong payload mã hóa **AES-256-GCM**. GCM xác thực ciphertext và header 29 byte thông qua AAD. Header và tiền tố độ dài nhìn thấy trên dây, còn nội dung JSON nằm trong ciphertext. Nonce 12 byte bằng tiền tố 4 byte cộng sequence 8 byte. Bên nhận kiểm tra đúng chiều, đúng phiên, đúng sequence kế tiếp và tag hợp lệ trước khi xử lý JSON.

RSA phù hợp để chuyển một lượng nhỏ vật liệu khóa. AES-GCM dùng cho nhiều bản tin và cung cấp kiểm tra toàn vẹn. Với cơ chế chuyển khóa bằng RSA dài hạn của đồ án, nếu khóa RSA riêng bị lộ, bản ghi bắt tay cũ thu thập được có thể bị giải mã. Đây là giới hạn về forward secrecy của thiết kế.

### A3.2 — Danh tính và mật khẩu

- **Đăng nhập.** `AUTH_LOGIN` thành công thì `AuthService` lấy danh tính từ bản ghi tài khoản và gắn `UserPrincipal` vào `ConnectionContext`. Dispatcher kiểm tra thao tác có cần đăng nhập. Service/repository kiểm tra tiếp quyền trên dataset dựa vào principal và quyền sở hữu hoặc hiển thị. Ví dụ, một người được nạp dataset công khai có thể vẫn thiếu quyền sửa dataset ấy. `PING` và một số thao tác Trial có thể dùng sau bắt tay khi chưa đăng nhập. `DATASET_LIST` lúc đó chỉ trả dataset công khai.
- **Lưu mật khẩu.** `PasswordHashService` dùng **PBKDF2WithHmacSHA256, 600.000 vòng, salt ngẫu nhiên 16 byte, kết quả dẫn xuất 32 byte**. DB giữ thuật toán, số vòng, salt và hash. Server tính lại khi đăng nhập và dùng `MessageDigest.isEqual()` để so giá trị. Salt riêng giúp cùng một mật khẩu tạo kết quả khác giữa các tài khoản và làm giảm giá trị của bảng băm tính sẵn. Server thực hiện phép băm giả khi không tìm thấy tài khoản, đồng thời trả thông báo đăng nhập sai chung.
- **Chống đầu vào sai.** Server kiểm tra độ dài trước khi cấp phát, xác thực khung trước khi đọc JSON, kiểm tra schema nghiêm ngặt rồi kiểm tra quy tắc nghiệp vụ và quyền. Ví dụ, trường thừa bị từ chối ở schema, còn cạnh đồ thị tham chiếu đỉnh không tồn tại bị từ chối ở nghiệp vụ. Rate limiter và semaphore giới hạn số lần thử xác thực và số phép băm đồng thời. Lỗi có thể dẫn tới phản hồi có mã hoặc đóng socket đó tùy tình huống ở A2.
- **Bí mật triển khai.** Khi trình bày, dùng file cấu hình mẫu và chỉ ra vị trí tạo hoặc nạp keystore. Giá trị thật của mật khẩu DB, khóa riêng, mật khẩu keystore và thông tin xác thực dịch vụ email thuộc cấu hình cục bộ. Pin SHA-256 là dấu vân tay của khóa công khai và cần được phân phối qua nguồn tin cậy. Kiểm tra cả các tệp Git đang theo dõi và lịch sử trước khi kết luận về tiêu chí bí mật. Quy tắc `.gitignore` cho biết cấu hình nào được loại trừ khi thêm file mới.

### Vấn đáp A3

**GV — Mã hóa lai nằm ở chỗ nào? Hai client dùng chung một khóa AES à?**  
**Em —** Client kiểm pin của khóa công khai server rồi dùng RSA-OAEP để bảo vệ vật liệu phiên gửi đi. Mỗi lần bắt tay sinh hai khóa AES-256 mới cho hai chiều. Sau trao khóa, mọi payload nghiệp vụ và phản hồi được AES-GCM bảo vệ. Header được xác thực bằng AAD và vẫn đọc được trên đường truyền.

**GV — Kẻ nghe lén phát lại khung đã bắt được thì chuyện gì xảy ra?**  
**Em —** Trong cùng phiên, khung cũ mang sequence đã dùng nên bị từ chối. Sang phiên khác, session và khóa đã đổi. Nếu sửa header hoặc ciphertext để thử hợp thức hóa khung, kiểm tra header hoặc tag sẽ thất bại. Gửi lại một thao tác bằng RPC mới hợp lệ là tình huống khác. Phần A4 dùng `idempotencyKey` để xử lý tình huống đó.

**GV — Bắt tay xong có tải được dataset riêng tư không?**  
**Em —** Bắt tay chỉ thiết lập kênh mã hóa. Client cần `AUTH_LOGIN` để server gắn principal vào socket. Dispatcher kiểm tra đã đăng nhập, sau đó tầng dữ liệu kiểm tra quyền với dataset cụ thể.

**GV — Vì sao vừa mã hóa mật khẩu khi gửi, vừa băm khi lưu?**  
**Em —** AES-GCM bảo vệ thông tin đăng nhập khi truyền tới server. PBKDF2 có salt bảo vệ dữ liệu xác thực trong DB. Khi kiểm tra mật khẩu, server dẫn xuất lại bằng salt đã lưu rồi so với hash. Hai cơ chế bảo vệ ở hai vị trí khác nhau.

**GV — Một client gửi JSON sai hoặc sửa một byte ciphertext thì cả server có dừng không?**  
**Em —** Nếu khung còn hợp lệ và JSON lỗi có UUID đáng tin cậy, server có thể trả lỗi đúng yêu cầu. Nếu tag GCM sai, server đóng socket đó và thu hồi tài nguyên. Em có thể dùng ca ba client để kiểm tra hai phiên còn lại vẫn gọi được `AUTH_ME`.

## 4. A4 — Cơ sở dữ liệu (0,5 điểm)

**Giảng viên chấm gì?** A4 chấm phần CSDL đã cài đặt trong sản phẩm. Thiết kế CSDL được chấm ở B2. Mức Đạt yêu cầu dùng hệ quản trị CSDL, đủ nhóm dữ liệu đề tài, có khóa và ràng buộc, dùng PreparedStatement hoặc JPA/Hibernate, xử lý tranh chấp bằng transaction hoặc khóa, chỉ server kết nối DB và dữ liệu còn sau khi khởi động lại server. Thiếu nhóm dữ liệu hoặc ràng buộc, ghép chuỗi SQL từ dữ liệu đầu vào hoặc còn lưu một phần dữ liệu bắt buộc trong file/bộ nhớ thuộc mức Đạt một phần. Không dùng CSDL hoặc để client kết nối trực tiếp DB thuộc mức Chưa đạt. Ảnh viện dẫn mục 2.5. Khi xác nhận đủ nhóm dữ liệu bắt buộc, cần đối chiếu với đề tài đầy đủ.

### A4.1 — Cài đặt và dữ liệu lưu

JavaFX gửi RPC tới server. Server dùng **JDBC trực tiếp và HikariCP** để mượn kết nối PostgreSQL. Repository nhận `Connection` từ service, bind dữ liệu bằng `PreparedStatement`, đọc `ResultSet` rồi ánh xạ sang record Java. Ví dụ, `UserRepository` truy vấn bằng `WHERE LOWER(username) = LOWER(?)` và gán tên bằng `setString`. Ký tự đặc biệt trong giá trị đã bind được xử lý như dữ liệu. Phản hồi đăng nhập lấy trường công khai từ DTO, còn hash và salt ở lại trong tầng xác thực/lưu trữ.

| Bảng | Vai trò và ví dụ ràng buộc |
| --- | --- |
| `users` | Hồ sơ và dữ liệu xác thực. UUID làm khóa chính. Username duy nhất, có unique index trên `LOWER(username)`. Migration V2 bổ sung cột email có thể rỗng |
| `datasets` | Dataset `GRAPH` hoặc `CPU`. `owner_id` tham chiếu `users` và có thể rỗng đối với dataset hệ thống. Nội dung và cấu hình là JSONB. Kiểm tra loại, quyền hiển thị, `version > 0` và `usage_count >= 0` |
| `dataset_load_events` | Sự kiện nạp tham chiếu dataset và tài khoản. Bộ `(dataset_id, user_id, idempotency_key)` duy nhất |
| `idempotency_records` | Dấu băm payload, snapshot phản hồi và hạn dùng. Bộ `(user_id, operation, idempotency_key)` duy nhất |
| `migration_history` | Lịch sử script và checksum để migrator theo dõi schema |

`V1__initial_schema.sql` tạo các bảng nghiệp vụ ban đầu. `V2__add_user_email.sql` cập nhật schema. Role migrator chạy DDL, role ứng dụng chạy các truy vấn nghiệp vụ. Các repository dùng `PreparedStatement` cho truy vấn có tham số. Migrator có thể dùng `Statement` để chạy nội dung script SQL có sẵn trong dự án.

### A4.2 — Một lượt nạp có ba thay đổi phải đi cùng nhau

1. Service gọi `executeInTransaction()`. Pool cho mượn một connection và tắt `autoCommit`. Các repository nhận cùng connection. Một connection khác sẽ nằm ngoài transaction này.
2. `DatasetLoadService` dùng advisory lock trong transaction theo phạm vi người dùng, operation và khóa để hai request cùng ý định không cùng thực hiện lần đầu. Sau đó service tra bản ghi idempotency và kiểm quyền.
3. Với lần thực hiện mới hợp lệ, service **ghi sự kiện nạp → tăng `usage_count = usage_count + 1` → lưu snapshot phản hồi**. Câu lệnh tăng đếm làm việc trực tiếp với giá trị hiện tại trong DB. Nếu cả ba bước thành công thì commit. Lỗi trước commit dẫn tới rollback các thay đổi chưa cam kết.
4. Khi thử lại thao tác đã commit, server kiểm tra khóa, dấu băm nội dung, hạn dùng và quyền truy cập hiện tại trước khi trả snapshot. Cùng khóa nhưng đổi nội dung dẫn tới `CONFLICT`. Mặc định bản ghi có hạn 24 giờ. Trong phạm vi cơ chế đã cài, replay hợp lệ giữ nguyên số lượt nạp. Các thao tác hỗ trợ gồm `DATASET_LOAD`, `DATASET_CREATE` và `DATASET_UPDATE`.

| Cơ chế | Trả lời câu hỏi nào? | Ví dụ |
| --- | --- | --- |
| `requestId` | Phản hồi này thuộc lần trao đổi nào? | Một lần gửi lại có thể dùng UUID mới và giữ nguyên `idempotencyKey` |
| `sequence` | Đây có phải khung mã hóa kế tiếp của chiều truyền này không? | Khung đã nhận rồi bị từ chối nếu phát lại trong cùng phiên |
| `version` | Bản tôi định sửa đã thay đổi chưa? | Hai phiên sửa bản 5, chỉ lần ghi khớp version mới thành công |
| `idempotencyKey` | Ý định nghiệp vụ này đã được thực hiện chưa? | Gửi lại cùng lượt nạp sau khi mất phản hồi |
| Transaction | Các thay đổi liên quan có được cam kết cùng nhau không? | Sự kiện, bộ đếm và snapshot cùng commit |

### Vấn đáp A4

**GV — Client truy cập dữ liệu qua đường nào? Em chỉ cách cài đặt truy vấn ở đâu?**  
**Em —** Client gửi lệnh qua TCP. Server giữ cấu hình JDBC, kiểm tra quyền và điều phối transaction. Repository bind giá trị bằng `PreparedStatement`, ví dụ truy vấn username với dấu hỏi và `setString`. Em có thể mở `ClientAsyncTransport` để chỉ đường gửi lệnh, rồi mở `DatabaseConnectionPool` và `UserRepository` để chỉ kết nối và truy vấn ở phía server.

**GV — Hai người cùng sửa dataset thì transaction đã đủ chưa?**  
**Em —** Nếu chỉ ghi trong transaction mà cả hai phiên đều có quyền sửa và dùng dữ liệu đã đọc cũ, lần ghi sau vẫn có thể ghi đè. Em gửi kèm phiên bản đã đọc. DB kiểm tra phiên bản ngay trong câu `UPDATE` và tăng version khi ghi thành công. Phiên dùng version cũ nhận `CONFLICT`.

**GV — Giả sử bộ đếm là 10. Server commit lượt nạp rồi client mất mạng. Nạp lại thì thành 12 à?**  
**Em —** Sau commit, bộ đếm là 11. Nếu đăng nhập lại cùng tài khoản và thử lại cùng nội dung, cùng `idempotencyKey` trong thời hạn, server có thể trả snapshot của lượt cũ sau khi kiểm lại quyền. Bộ đếm vẫn 11. Một lượt nạp mới dùng khóa khác và khi thành công sẽ tăng thêm một.

**GV — Em chứng minh dữ liệu còn sau khi restart thế nào?**  
**Em —** Em lưu một dataset Graph hoặc CPU, ghi lại ID, version và một thay đổi dễ nhận biết. Em tắt server rồi khởi động lại với cùng PostgreSQL và schema. Sau khi client kết nối và đăng nhập lại, em nạp đúng ID rồi so nội dung, cấu hình và version. Repo có `ServerDatasetDurablePersistenceTest` kiểm tra cả Graph và CPU qua một lần tạo lại server và pool.

## 5. Kịch bản báo cáo tiến độ và demo

Ảnh báo cáo tiến độ quy định hai lần tại lớp vào **tuần 10 và tuần 11**, khoảng **7–8 phút mỗi nhóm**, demo trực tiếp và trả lời giảng viên. Tất cả thành viên có mặt, không cần slide. Hai lần cộng **10% điểm bài tập**, mỗi lần 5%.

| Mốc | Nội dung theo ảnh |
| --- | --- |
| Tuần 10 | Hoàn tất thiết kế giao thức gồm danh sách lệnh và định dạng bản tin, hoàn tất thiết kế CSDL, client kết nối được, đăng nhập chạy được, nhiều client cùng được phục vụ và hoàn thành khoảng 40% bảng đối chiếu |
| Tuần 11 | Hoàn thành khoảng 80% bảng đối chiếu, mã hóa lai chạy được, triển khai thử server lên VPS và có bản nháp báo cáo chương 1–3 |

**Thời lượng tập thử.** Dành 30 giây giới thiệu, 2 phút 15 giây cho A2, 1 phút 30 giây cho A3, 1 phút 30 giây cho A4 và 1 phút 45 giây trả lời câu hỏi. Tổng 7 phút 30 giây. Khi demo bị gián đoạn, có thể trình bày test đúng tình huống và cho biết trạng thái kiểm chứng thực tế.

| Phần | Thao tác chuẩn bị | Dấu hiệu cần quan sát |
| --- | --- | --- |
| A2 — nhiều client và mất kết nối | Mở hai client cùng kết nối server. Gọi thao tác ở cả hai. Tắt đột ngột một client rồi gọi lại từ client còn lại. Dùng test nếu cần chứng minh tác vụ thật sự chồng thời gian | Client còn lại tiếp tục nhận phản hồi. Phiên đã đóng được gỡ khi server phát hiện. Thử kết nối mới để kiểm tra khả năng thu hồi chỗ |
| A3 — phiên mã hóa và lỗi đầu vào | Demo đăng nhập qua TCP, chỉ mã kiểm pin và sinh khóa. Dùng fixture kiểm thử để gửi khung bị sửa hoặc JSON sai schema qua kênh hợp lệ | Khung sửa bị từ chối trong kết nối đó. Yêu cầu lỗi còn định danh được nhận mã lỗi. Các client hợp lệ vẫn gọi được `AUTH_ME` |
| A4 — xung đột và lưu bền | Với hai phiên của chủ sở hữu, mở cùng version rồi lưu lần lượt. Sau đó dừng, mở lại server với cùng DB và nạp dataset | Lần ghi dùng bản cũ nhận `CONFLICT`. Sau restart, bản đã commit giữ đúng nội dung và version |
| Câu hỏi sâu — mất phản hồi sau commit | Dùng ca kiểm thử có điểm ngắt sau commit, gửi lại cùng tài khoản và khóa | Thao tác đã commit không tạo thêm bản ghi hoặc tăng bộ đếm lần nữa |

Tài liệu bàn giao ghi nhận môi trường **local/localhost**. VPS là yêu cầu của mốc tuần 11. Nếu trình bày kết quả VPS hoặc hai máy qua LAN/Internet, cần có bằng chứng từ lần chạy tương ứng. Các ca test được dẫn dưới đây là vị trí tra cứu và chuẩn bị demo. Lượt soạn tài liệu này đối chiếu tài liệu và mã nguồn, chưa chạy lại test.

## 6. Nguồn và điểm mở khi giảng viên yêu cầu chỉ mã

| Phần | HTML đã tổng hợp | Mã hoặc test để mở trong repo |
| --- | --- | --- |
| A2 | `KyThuatMang.html`, `thiet-ke-giao-thuc.html`, `ShouldRead.html` chương 2–4 | `FrameReader`, `FrameLimits`, `OperationType`, `ClientAsyncTransport`, `AlgoVisualServer`, `ServerConnectionHandler`, `RequestLifecycle`. Test `FramingTest`, `ServerConcurrencyAndAdmissionTest`, `ServerCancellationAndDeadlineTest` |
| A3 | `thiet-ke-xac-thuc-va-bao-mat.html`, `ShouldRead.html` chương 5 | `ClientHandshakeHandler`, `ServerHandshakeHandler`, `EncryptedChannel`, `PasswordHashService`, `OperationDispatcher`. Test `HandshakeIntegrationTest`, `EncryptedChannelTest`, `PasswordHashServiceTest`, `ServerThreeClientFaultIsolationTest` |
| A4 | `thiet-ke-truy-cap-co-so-du-lieu.html`, `ShouldRead.html` chương 6 | `server/src/main/resources/db/migration/`, `UserRepository`, `DatasetRepository`, `DatasetLoadService`, `DatabaseConnectionPool`. Test `OwnerPersistenceIntegrationTest`, `ServerDatasetDurablePersistenceTest`, `ClientDatasetRemoteAdapterTest` |

Tiêu chí và lịch báo cáo lấy từ bốn ảnh người dùng cung cấp. Các tài liệu repo để đối chiếu thêm gồm `docs/backend/PROTOCOL_V1.md`, `docs/backend/OPERATION_SCHEMAS.md`, `docs/BAN_GIAO.md` và `docs/KIEM_CHUNG.md`. Báo cáo kiểm chứng có các mốc cụ thể. Khi nói về kết quả test, gắn kết quả với đúng lần chạy và đúng phạm vi.

## 7. Prompt để dán vào NotebookLM

Thêm tệp này làm nguồn. Dán một trong hai đoạn dưới đây vào Chat. Với bài giảng dạng nghe, có thể dùng đoạn đầu trong phần tùy chỉnh Audio Overview của Studio.

### Prompt tạo bài giảng

> Dựa trên nguồn NotebookLM.md, hãy tạo một bài giảng bằng tiếng Việt để tôi hiểu và có thể vấn đáp về đồ án AlgoVisual môn Lập trình ứng dụng Mạng. Mở đầu bằng tình huống người dùng đăng nhập và nạp dataset, rồi giải thích lần lượt A2, A3, A4 theo thứ tự dữ liệu đi qua hệ thống. Với mỗi phần, hãy giải thích cơ chế, lý do chọn, lỗi có thể xảy ra và cách chỉ ra bằng chứng khi demo. Dùng ví dụ thân khung 145 byte, hai phiên sửa cùng version 5 và lượt nạp đã commit nhưng mất phản hồi. Dành một lượt hỏi đáp cho sự khác nhau giữa requestId, sequence, version và idempotencyKey. Mỗi phần có hai câu hỏi đào sâu và câu trả lời mẫu 30–45 giây. Phân biệt tiêu chí chấm trong ảnh, tính năng có trong mã, kết quả test được ghi nhận và ca demo dự kiến. Kết bài bằng phần mở đầu 30 giây và nhịp demo 7 phút 30 giây.

### Prompt luyện vấn đáp từng câu

> Đóng vai giảng viên chấm A2, A3, A4 theo tài liệu NotebookLM.md. Mỗi lượt chỉ hỏi một câu và chờ tôi trả lời. Sau khi tôi trả lời, chỉ ra chỗ đúng, chỗ thiếu cơ chế hoặc thiếu bằng chứng, rồi đưa một câu trả lời mẫu ngắn và hỏi tiếp một câu đào sâu. Bắt đầu bằng câu hỏi cách server tìm điểm kết thúc bản tin TCP, sau đó chuyển sang mã hóa lai và xử lý mất phản hồi sau commit. Cuối buổi, cho tôi ba ý tôi còn yếu nhất kèm tên mục trong tài liệu để ôn lại.
