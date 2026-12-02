# Kiểm tra giao diện thanh toán Manager — 02/12/2026

- Bảng được gộp thành 6 cột: đơn hàng, khách hàng, số tiền và phương thức, trạng thái và ngày thanh toán, mã giao dịch, thao tác.
- Mã thanh toán nằm dưới mã đơn; mã giao dịch dài xuống dòng và giữ nguyên nội dung.
- Màn hình từ 1280px trở xuống chuyển sang thẻ có nhãn như danh sách đơn hàng.
- Kiểm tra trên ứng dụng local với dữ liệu database hiện có, chỉ đọc và lọc; không bấm xác nhận thu tiền hay cập nhật giao dịch.
- Đạt ở các chiều rộng 1920, 1440, 1024, 390px: không tràn ngang trang hoặc bảng, các ô và nút thao tác nằm trong vùng hiển thị.
- Đối chiếu đủ số dòng, tên khách, mã đơn, mã giao dịch và liên kết chi tiết với API. Bộ lọc VNPay hoạt động, không có lỗi JavaScript.
- Kiểm tra tổng hợp trước push: 495 test liên quan đạt, không lỗi và không bỏ qua; kiểm tra cú pháp JavaScript đạt.

Ảnh: [Desktop](../screenshots/payments-layout-20261202/1440.png), [Mobile](../screenshots/payments-layout-20261202/390.png).
