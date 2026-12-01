# VNPay Sandbox — luồng thanh toán nhanh

Chức năng cho phép khách đặt mua xe và thanh toán online qua VNPay. Website tạo đơn, chuyển khách sang VNPay, xác minh kết quả rồi cập nhật trạng thái thanh toán.

Điều kiện: ứng dụng chạy tại **http://localhost:8080**, hai mã `VNPAY_TMN_CODE` và `VNPAY_HASH_SECRET` đã điền trong `backend/.env`. Sau khi đổi `.env`, khởi động lại ứng dụng. Dùng **Sandbox** với thẻ thử bên dưới.

## 1. Luồng tổng quan

**Đăng nhập → Chọn xe/màu/số lượng → Mua ngay hoặc Giỏ hàng → Nhập thông tin nhận hàng → Chọn VNPay → Đặt đơn → Chọn NCB → Nhập thẻ và OTP → Quay về website → Thanh toán thành công.**

- Khi tạo đơn: đơn **Chờ xử lý**, thanh toán **Chờ thanh toán**.
- Sau kết quả VNPay hợp lệ: thanh toán **Đã thanh toán (PAID)**; đơn mới chuyển sang **Đã xác nhận (CONFIRMED)**.
- Cửa hàng tiếp tục chuẩn bị và giao xe. Thanh toán thành công không có nghĩa đã giao xe.

## 2. Dữ liệu khách mẫu

Có thể dùng tài khoản thử đã tạo: **`vnpay.demo20261202`**, mật khẩu **`VnPayDemo@123`**.

Chọn **DIBAO Amy**, màu **Xanh lam**, số lượng **1**, rồi bấm **Mua ngay**. Nếu hết hàng, chọn màu hoặc mẫu xe khác còn hàng.

| Thông tin tại trang thanh toán | Giá trị mẫu |
|---|---|
| Họ và tên | Nguyễn Văn An |
| Số điện thoại | `0901234567` |
| Email | `vnpay.demo20261202@example.com` |
| Hình thức nhận hàng | Giao hàng tại nhà |
| Tỉnh/Thành phố | Hồ Chí Minh |
| Địa chỉ nhận hàng | 12 Nguyễn Huệ, phường Sài Gòn |
| Ghi chú | ĐƠN THỬ VNPAY SANDBOX - KHÔNG GIAO XE THẬT |
| Phương thức thanh toán | Thanh toán online qua VNPay |
| Mã khuyến mãi | Để trống |

Kiểm tra tổng tiền trên giao diện rồi bấm **Đặt đơn và thanh toán VNPay**. Lượt mẫu đã thử: giá xe **17.700.000₫** + phí giao **200.000₫** = **17.900.000₫**; đơn mới có thể khác nếu giá/phí thay đổi.

## 3. Thao tác trên VNPay

1. Chọn **Thẻ nội địa và tài khoản ngân hàng** → tìm và chọn **NCB**.
2. Nhập thông tin thẻ thử:

| Trường | Giá trị |
|---|---|
| Số thẻ | `9704198526191432198` |
| Tên chủ thẻ | `NGUYEN VAN A` |
| Ngày phát hành | `07/15` |
| OTP | `123456` |

3. Bấm **Tiếp tục** → **Đồng ý & Tiếp tục** tại hộp điều khoản Sandbox.
4. Nhập OTP **123456** → bấm **Thanh toán**.
5. Chờ VNPay chuyển về website. Giữ ứng dụng đang chạy và không đóng tab giữa chừng.

Thẻ trên chỉ dùng trong môi trường Sandbox. [Nguồn thẻ thử của VNPay](https://sandbox.vnpayment.vn/apis/files/Guid_Plugin_WooCommerce_VNpay.pdf).

## 4. Kiểm tra thanh toán thành công

- Trang kết quả hiển thị **Thanh toán thành công**, mã đơn, số tiền và mã giao dịch VNPay.
- Vào **Tài khoản → Đơn hàng → Chi tiết**: thanh toán là **Đã thanh toán**.
- Manager vào **Thanh toán**, tìm mã đơn để xem phương thức VNPay, mã giao dịch và ngày thanh toán; không cần bấm **Xác nhận đã thu**.

Lượt đã chạy thành công trên Chrome ngày **02/12/2026**:

| Mục | Kết quả |
|---|---|
| Mã đơn | `ORD-20261202-C8727793` |
| Tổng tiền Sandbox | 17.900.000₫ |
| Mã giao dịch VNPay | `15755848` |
| Thanh toán | `PAID` — Đã thanh toán |
| Đơn hàng | `CONFIRMED` — Đã xác nhận |

[Ảnh và báo cáo kiểm tra](QA/KIEM_TRA_VNPAY_2026-12-02.md).

**Lưu ý local:** lượt trên cập nhật qua trang Return `/payment/return`. IPN từ máy chủ VNPay chưa được kiểm tra vì URL vẫn là localhost; muốn thử IPN cần HTTPS công khai và đăng ký callback với VNPay.
