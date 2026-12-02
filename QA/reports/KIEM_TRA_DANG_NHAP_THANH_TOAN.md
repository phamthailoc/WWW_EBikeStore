# Kiểm tra đăng nhập trước thanh toán — 02/12/2026

## Luồng hiện tại

1. Khách chưa đăng nhập được xem xe, thêm giỏ và xem báo giá.
2. Chọn Thanh toán/Mua ngay sẽ chuyển tới đăng nhập; có liên kết đăng ký.
3. Đăng nhập xong quay đúng trang thanh toán, giữ giỏ hoặc xe Mua ngay. Giỏ khách được gộp với giỏ tài khoản.
4. Thông tin tài khoản được điền sẵn. Khách kiểm tra địa chỉ, số điện thoại và phương thức thanh toán trước khi đặt.
5. Đơn mới luôn thuộc tài khoản đã đăng nhập, kể cả khi email người nhận khác email tài khoản. Trang thành công có nút **Xem đơn hàng của tôi**.
6. Đăng xuất/hết phiên trong lúc đặt đơn sẽ chuyển về đăng nhập; không tạo đơn ẩn danh.

Backend chặn tạo đơn và tạo thanh toán VNPay khi chưa đăng nhập. Báo giá và callback VNPay vẫn công khai theo luồng tích hợp. Không cần thay đổi schema, không xóa đơn vãng lai cũ; chức năng liên kết đơn cũ vẫn được giữ cho dữ liệu lịch sử. Các báo cáo đặt đơn vãng lai trước ngày này là kết quả của luồng cũ.

## Kiểm chứng

- 20 tình huống API với MariaDB riêng: chặn truy cập ẩn danh, không trừ kho khi bị từ chối, gộp giỏ, đơn thuộc tài khoản, bảo vệ truy cập chéo, giỏ sau đăng nhập lại, URL VNPay và callback.
- 8 tình huống Chrome thực tế, không giả lập API: giỏ → đăng nhập → thanh toán → đơn của tôi → hủy; Mua ngay → đăng ký → đăng nhập; giữ xe khi hết phiên. Kiểm tra màn hình 1440px và 390px.
- Bộ Maven: 3.962 test, 3.641 đạt, 321 bỏ qua theo điều kiện môi trường, không lỗi. Các bộ Selenium tùy chọn đã cập nhật fixture và biên dịch; không tính là đã chạy toàn bộ Selenium.
- Database kiểm thử được xóa sau khi kết thúc. Không thực hiện giao dịch ngân hàng trong lần kiểm tra này.

## Ảnh minh chứng

- [Yêu cầu đăng nhập](../screenshots/authenticated-checkout-20261202/01-login-required.png)
- [Thanh toán bằng tài khoản](../screenshots/authenticated-checkout-20261202/02-account-checkout.png)
- [Đơn thuộc khách hàng](../screenshots/authenticated-checkout-20261202/03-owned-order.png)
- [Đăng ký rồi quay về Mua ngay trên điện thoại](../screenshots/authenticated-checkout-20261202/04-signup-return-mobile.png)
