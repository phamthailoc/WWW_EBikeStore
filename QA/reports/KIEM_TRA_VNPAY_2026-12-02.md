# Kiểm tra VNPay ngày 02/12/2026

## Đã kiểm tra

- `App/.env` có TmnCode và HashSecret, URL thanh toán là Sandbox. Không ghi giá trị hai mã vào báo cáo/log kiểm tra.
- Ứng dụng chính đã khởi động lại và hiển thị phương thức VNPay tại checkout.
- 132 kiểm tra đạt: `VnPayUtilTest`, `VnPayServiceImplTest`, `VnPayLateResultTest`, `OrderControllersTest`. Bao gồm tạo chữ ký, kết quả thành công/thất bại, số tiền sai, chữ ký sai, callback lặp và kết quả đến sau khi hủy; các test dịch vụ dùng dữ liệu giả lập.
- Database thử riêng, ứng dụng cổng 8082: đăng ký khách thử, đăng nhập, thêm xe vào giỏ, điền thông tin TP.HCM bằng trình duyệt, chọn VNPay và tạo đơn chờ thanh toán. Tạo URL VNPay trả HTTP 200, số tiền lấy từ đơn trên server. Không thay đổi đơn hiện có trong database chính.
- Chuẩn hóa loopback IPv6 của Windows thành `127.0.0.1`, vẫn bỏ qua các header IP do client tự gửi.
- Khi chưa cấu hình merchant, callback giả bị từ chối thay vì phát sinh lỗi tạo HMAC với khóa trống.
- Callback IPN không có chữ ký gửi từ máy local bị từ chối với mã `97`.
- HTTP GET trực tiếp tới Sandbox bằng URL đã ký và Return URL `http://localhost:8080/payment/return` trong `.env`: tới `/paymentv2/Transaction/PaymentMethod.html`, có phương thức NCB. Lượt thăm dò dùng Return URL ở cổng thử 8082 gặp trang lỗi chung.

## Giới hạn

- Giai đoạn đầu, Edge headless bị `ERR_NETWORK_ACCESS_DENIED`. Sau đó theo yêu cầu người dùng, đã chuyển sang Chrome của người dùng và **thanh toán Sandbox thành công đầu-cuối**, gồm nhập thẻ NCB, đồng ý điều khoản Sandbox, nhập OTP `123456`, VNPay chuyển về website và backend xác minh kết quả.
- IPN vẫn là URL localhost: máy chủ VNPay không truy cập được. Chưa kiểm tra IPN từ VNPay; cần HTTPS công khai và đăng ký URL với merchant.
- Không dùng callback tự ký để giả danh kết quả thanh toán thật của VNPay trong database chính.
- Database thử và tiến trình thử được dọn sau kiểm tra. Ứng dụng chính giữ cổng 8080.

## Kết quả thực tế trên Chrome người dùng

| Mục | Kết quả |
|---|---|
| Tài khoản khách thử đã tạo | `vnpay.demo20261202` |
| Email minh họa | `vnpay.demo20261202@example.com` |
| Người nhận | Nguyễn Văn An, `0901234567` |
| Địa chỉ | 12 Nguyễn Huệ, phường Sài Gòn, Hồ Chí Minh |
| Xe | DIBAO Amy, xanh lam, số lượng 1 |
| Giá xe / phí giao xe | 17.700.000 / 200.000 VND |
| Tổng thanh toán Sandbox | 17.900.000 VND |
| Đơn hàng | `ORD-20261202-C8727793`, ID `12` |
| Ngân hàng / thẻ | NCB, thẻ test kết thúc `2198` |
| Mã giao dịch VNPay | `15755848` |
| Kết quả cổng | ResponseCode `00`, TransactionStatus `00` |
| Database sau Return hợp lệ | Order `CONFIRMED`, Payment `VNPAY / PAID` |
| Thời điểm ghi nhận | 02:30:42 ngày 02/12/2026, giờ Việt Nam |
| Gọi lại Return đã ký | Vẫn thành công, chỉ một bản ghi payment; thời điểm ghi nhận giữ nguyên |

Đã đối chiếu bằng trang kết quả trên Chrome, API đơn hàng của tài khoản khách và truy vấn chỉ đọc database chính. Phiên tab Manager đang mở không có quyền truy cập API Manager tại thời điểm kiểm tra (403), nên không coi đó là một lượt kiểm tra giao diện Manager thành công.

Đơn Sandbox và tài khoản demo **được giữ lại trong database chính để người dùng xem lại**, có ghi chú “ĐƠN THỬ VNPAY SANDBOX - KHÔNG GIAO XE THẬT”. Đơn thử tạo các tác động tồn kho/doanh thu như một đơn đã thanh toán trong dữ liệu phát triển. Các đơn có sẵn của người dùng không được sửa. Database riêng của giai đoạn kiểm tra ban đầu đã được xóa.

Ảnh trang kết quả: [01-thanh-toan-thanh-cong.png](../screenshots/vnpay-sandbox-20261202/01-thanh-toan-thanh-cong.png).

## Người dùng thử tiếp

Làm theo [HUONG_DAN_VNPAY.md](../../App/HUONG_DAN_VNPAY.md), phần 3: tạo đơn ở cổng 8080, chọn VNPay, chọn NCB, nhập thẻ thử/OTP VNPay công bố và quay về website. Đối chiếu mã đơn, mã giao dịch và trạng thái thanh toán ở cả tài khoản khách và trang Thanh toán của Manager.
