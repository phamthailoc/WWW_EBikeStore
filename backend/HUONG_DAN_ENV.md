# Cấu hình môi trường và lấy key

## 1. File cần sửa và cách chạy

Sửa `backend/.env`. File `.env.example` là mẫu để chia sẻ trong Git. `.env` đã được `.gitignore` loại khỏi Git. Bản `.env` local được tạo với kết nối MariaDB hiện tại và hai khóa JWT/OTP ngẫu nhiên riêng biệt.

Chạy từ thư mục `backend` để thư viện `spring-dotenv` tìm thấy `.env`.

```powershell
cd backend
mvn spring-boot:run
```

Nếu Maven chưa có trong PATH, máy hiện tại có thể dùng lệnh sau từ thư mục `backend`.

```powershell
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.1\plugins\maven\lib\maven3\bin\mvn.cmd' spring-boot:run
```

Với JAR đã build, chạy `java -jar target/ebike-backend-1.0.0.jar` từ `backend`. Trong IntelliJ đặt Working directory là thư mục `backend`. Khởi động lại ứng dụng sau mỗi lần sửa `.env`. Biến môi trường của tiến trình có thể ghi đè giá trị trong file, kể cả biến đã đặt trong cấu hình Run của IDE.

## 2. Database và khóa nội bộ

- `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` phải khớp MariaDB của bạn. File local đang dùng database `ebike_db` trên máy này.
- Database hiện có dữ liệu. Chỉ nạp `database/setup_ebike_database.sql` khi tạo database mới, vì script xóa và tạo lại bảng. Khi nâng cấp DB cũ dùng các script cập nhật còn thiếu theo README.
- `APP_JWT_SECRET` ký token đăng nhập. `APP_ORDER_EMAIL_OTP_HMAC_SECRET` băm mã OTP và thông tin giới hạn gửi. Hai khóa được sinh tại máy, không cần đăng ký dịch vụ.
- Đổi khóa JWT làm token đăng nhập cũ hết hiệu lực. Đổi khóa OTP làm các mã đang chờ không xác minh được.

Muốn tự tạo lại một khóa, chạy lệnh sau, rồi dán kết quả vào biến tương ứng. Chạy hai lần để có hai khóa riêng.

```powershell
$secretBytes = New-Object byte[] 48
$secretGenerator = [Security.Cryptography.RandomNumberGenerator]::Create()
$secretGenerator.GetBytes($secretBytes)
$secretGenerator.Dispose()
[Convert]::ToBase64String($secretBytes)
```

## 3. Gemini AI cho chatbot

1. Đăng nhập Google AI Studio, mở API Keys và chọn Create API key trong project của bạn. Nếu đã có Google Cloud project, có thể cần import project vào AI Studio trước.
2. Copy key vào `GEMINI_AI_KEY` trong `.env`, giữ `GEMINI_AI_ENABLED=true`.
3. `GEMINI_AI_MODEL` và `GEMINI_AI_FALLBACK_MODELS` đang giữ mặc định của code. Nếu tài khoản báo model không hỗ trợ hoặc không tồn tại, chọn model mà project của bạn được cấp quyền rồi cập nhật tên tại đây.
4. Khởi động lại, mở `/chatbot` và hỏi thử. Có key vẫn có thể bị từ chối do quota, quyền hoặc model. Khi đó backend dùng dữ liệu DB/FAQ/PDF để trả lời.

Trong Network của trình duyệt, mở phản hồi `POST /api/v1/chatbot/ask`. `matchedIntent=ai_rag_light` cho biết lần đó dùng câu trả lời Gemini. Các giá trị `product_recommendation`, `showroom_context`, `pdf_knowledge`… cho biết lần đó dùng phần trả lời theo quy tắc. Key được giữ ở backend.

Nguồn lấy key và quản lý project nằm trong [hướng dẫn Gemini chính thức](https://ai.google.dev/gemini-api/docs/api-key). Trang tạo key là [Google AI Studio](https://aistudio.google.com/apikey).

## 4. Gmail SMTP để gửi email và OTP

1. Bật xác minh hai bước cho tài khoản Google rồi tạo App password nếu tài khoản hỗ trợ. Dùng mật khẩu ứng dụng này cho `SMTP_PASS`.
2. Đặt các biến dưới đây với email của bạn.

```dotenv
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_USER=your-email@gmail.com
SMTP_PASS=your-app-password
SMTP_AUTH=true
SMTP_STARTTLS_ENABLE=true
ORDER_EMAIL_OTP_FROM=your-email@gmail.com
ORDER_EMAIL_OTP_MAIL_ENABLED=true
```

Bật `ORDER_EMAIL_OTP_REQUIRED=true` nếu muốn bắt buộc xác minh email khi đặt hàng. Các nhóm email còn lại có công tắc riêng trong `.env`, như `APP_ACCOUNT_MAIL_ENABLED`, `STOCK_ALERT_MAIL_ENABLED`, `DOCUMENTS_MAIL_ENABLED`. Chuyển nhóm muốn dùng sang `true`, khởi động lại và thử chức năng tương ứng.

Điều kiện tạo mật khẩu ứng dụng nằm trong [Gmail Help](https://support.google.com/mail/answer/185833). Cấu hình cổng 587/STARTTLS nằm trong [tài liệu SMTP của Google](https://developers.google.com/workspace/gmail/imap/imap-smtp).

## 5. VNPay sandbox

Đăng ký merchant thử nghiệm tại [VNPay sandbox](https://sandbox.vnpayment.vn/devreg/). Lấy Terminal ID/TmnCode và HashSecret từ thông tin kết nối được VNPay cấp, rồi điền `VNPAY_TMN_CODE` và `VNPAY_HASH_SECRET`.

Giữ `VNPAY_PAY_URL` sandbox khi thử nghiệm. `VNPAY_RETURN_URL` là trang trình duyệt quay về sau thanh toán. `VNPAY_IPN_URL` là endpoint VNPay gọi từ máy chủ của họ, cần địa chỉ HTTPS công khai trỏ tới `/api/v1/payments/vnpay/ipn` để kiểm tra IPN đầy đủ. Khi đổi tên miền cập nhật cả hai URL và `APP_PUBLIC_BASE_URL`.

Quy trình đăng ký và tích hợp được mô tả trong [tài liệu VNPay](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html).

## 6. Ảnh upload local

`APP_STORAGE_LOCAL_DIRECTORY=uploads` lưu ảnh Admin upload tại `backend/uploads/products/` khi chạy từ `backend`. Backend tự tạo thư mục khi upload lần đầu, DB lưu URL `/uploads/products/...` và provider `LOCAL`. Ảnh catalogue có sẵn tiếp tục dùng `/images/...`.

Có thể đặt biến này thành đường dẫn tuyệt đối đến ổ lưu ảnh trên server. Thư mục cần quyền đọc/ghi của tiến trình Java. Sao lưu cả thư mục ảnh và database, khi chuyển máy cần copy cả hai. Upload nằm ngoài JAR nên build lại vẫn giữ file. Thư mục `backend/uploads/` đã được Git bỏ qua.

Khi thay ảnh, file cũ được dọn sau commit DB. Nếu rollback thì file mới được dọn. Nếu ổ đĩa không cho xóa file cũ, hệ thống ghi cảnh báo vào log để quản trị viên dọn file còn dư. Các cột metadata cũ như `s3_key` được giữ để tương thích DB/API. Với ảnh local mới, cột đó chứa đường dẫn tương đối trong thư mục upload. Các ảnh tĩnh có sẵn chỉ bị gỡ khỏi danh sách DB khi xóa qua Admin.

## 7. Khi đưa lên server

Chọn profile bằng biến môi trường của tiến trình `SPRING_PROFILES_ACTIVE=prod` hoặc tham số `java -jar target/ebike-backend-1.0.0.jar --spring.profiles.active=prod`. Spring chọn profile sớm, trước thời điểm thư viện nạp `.env`, nên chọn profile theo một trong hai cách này. Mặc định ứng dụng dùng `dev`.

Đặt URL công khai đúng tên miền và `APP_AUTH_COOKIE_SECURE=true` khi phục vụ HTTPS. Cấp thông tin DB, JWT, OTP, SMTP và các dịch vụ sử dụng qua môi trường server hoặc secret manager. File local hiện tại được chuẩn bị cho `dev`.

Các giới hạn nghiệp vụ, lịch chạy job và cấu hình nâng cao giữ mặc định trong `application.properties`; xem bảng biến môi trường ở README khi cần điều chỉnh. Redis và Flyway hiện đã được gỡ khỏi dự án nên không có nhóm biến tương ứng trong mẫu.
