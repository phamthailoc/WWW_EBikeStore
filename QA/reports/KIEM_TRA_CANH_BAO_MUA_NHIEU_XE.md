# Cảnh báo mua từ 5 xe — kiểm tra ngày 02/12/2026

## Quy tắc đã triển khai

| Đối tượng | Hành vi |
|---|---|
| Khách hàng | Giỏ hàng và trang thanh toán cảnh báo khi tổng số xe đang chọn từ 5 trở lên; vẫn cho tiếp tục đặt hàng |
| Manager | Trong danh sách và chi tiết đơn, hiển thị tổng xe của các đơn cùng tài khoản **hoặc** số điện thoại trong 24 giờ gần nhất nếu đạt ngưỡng 5 xe |
| Xác minh | Nhân viên có quyền cập nhật đơn bấm **Đã xác minh**, xác nhận trong hộp thoại; lưu người xác minh và thời gian |
| Trạng thái đơn/thanh toán | Không bị thay đổi bởi thao tác xác minh, không chặn hoặc tự hủy đơn |

- Cộng tất cả mẫu và màu; mỗi đơn khớp cả tài khoản lẫn số điện thoại vẫn chỉ được tính một lần.
- Khách vãng lai được đối chiếu theo số điện thoại; số trống không dùng để gom khách không liên quan.
- Chỉ đếm xe điện (`E_BIKE`, `E_SCOOTER`, `E_MOTORBIKE`), không đếm pin/phụ kiện.
- Không tính đơn đã hủy, đơn trước cửa sổ 24 giờ hoặc thời gian tạo ở tương lai. Đơn đã giao vẫn được tính nếu được đặt trong 24 giờ.
- Đây là cửa sổ **24 giờ lùi từ thời điểm kiểm tra**, không phải theo ngày lịch. Khi tổng giảm dưới 5 hoặc hết cửa sổ, cảnh báo hiện tại không còn hiển thị.
- Xác minh được ghi nhận theo từng đơn, cho đúng nhóm đơn/số lượng tại thời điểm đó. Nếu có mua thêm làm nhóm đơn thay đổi và tổng vẫn từ 5 xe, cảnh báo cần xác minh xuất hiện lại.
- Khách chỉ thấy cảnh báo theo số xe đang chọn; không được truy cập dữ liệu cảnh báo riêng của Manager.
- Manager nhấn **Làm mới** hoặc mở lại trang để cập nhật đơn vừa phát sinh; không triển khai thông báo đẩy hay tự gọi khách.

## Ví dụ

1. Một đơn có 5 xe: khách thấy cảnh báo, đặt đơn vẫn thành công; Manager thấy **5 xe/24 giờ · Cần xác minh**.
2. Hai đơn cùng tài khoản gồm 2 xe + 3 xe, dù khác số điện thoại nhận hàng: đạt 5 xe, có cảnh báo.
3. Khách đăng nhập và khách vãng lai dùng cùng số điện thoại, cộng đủ 5 xe: có cảnh báo.
4. Hai khách khác tài khoản và khác số điện thoại, mỗi người 3 xe: không gom thành 6 xe.
5. Manager xác minh nhu cầu: cờ chuyển thành **Đã xác minh**; đơn vẫn giữ nguyên trạng thái hiện có, không được coi là đã thu tiền hay đã giao xe.

## Kết quả kiểm tra

| Nhóm | Kết quả |
|---|---|
| Unit/controller: `BulkOrderReviewServiceTest`, `OrderControllersTest` | **49 đạt**, không lỗi, không bỏ qua |
| API trên MariaDB thật trong database tạm | **15/15 đạt** |
| Giao diện trên Edge headless | **6/6 đạt**, không lỗi JavaScript |

Các ca chính: dưới ngưỡng/đúng ngưỡng, cộng nhiều đơn và mẫu xe, khớp tài khoản hoặc điện thoại, không đếm trùng, loại đơn hủy/quá hạn/tương lai, không đếm pin/phụ kiện, lưu xác minh, phát hiện mua thêm sau xác minh, không đổi đơn/thanh toán, khách và tài khoản chỉ xem bị chặn xác minh.

Kiểm tra trình duyệt bao gồm giảm số lượng xuống 4 làm cảnh báo biến mất, tăng lại 5 làm cảnh báo xuất hiện, nút đặt hàng vẫn sử dụng được, Manager bấm xác minh qua hộp thoại và xem lại thông tin đã lưu ở chi tiết đơn. Bản JavaScript cuối cùng của bảng đơn được phục vụ từ source trong lượt kiểm tra trình duyệt; backend dùng JAR đã build. Bản chạy chính sau kiểm tra được đóng gói lại với cùng source đó.

Ảnh từ database thử:

- [Khách chọn 5 xe tại bước thanh toán](../screenshots/bulk-review-20261202/01-buyer-five-vehicles.png).
- [Manager ghi nhận xác minh](../screenshots/bulk-review-20261202/02-manager-verified.png).

Tài khoản, đơn thử và quyền chỉ xem được tạo trong **database tạm riêng**, không sửa đơn của người dùng trong database chính. Giới hạn tần suất chỉ tắt trên tiến trình thử để chạy nhiều ca liên tiếp. Database tạm được dọn sau kiểm tra.

## Database và chạy ứng dụng

Database đang dùng cần chạy `App/database/update_order_bulk_verifications.sql` trước khi chạy bản mới. File chạy lặp được, không reset dữ liệu. Database cài mới đã có thay đổi trong SQL setup. Migration đã áp dụng trên database local và ứng dụng chính được chạy lại trên cổng 8080.
