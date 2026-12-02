# Giỏ hàng theo tài khoản — kết quả kiểm tra ngày 02/12/2026

## Hành vi đã triển khai

| Trường hợp | Cách xử lý |
|---|---|
| Khách chưa đăng nhập | Giỏ lưu trong HTTP session |
| Tài khoản đã đăng nhập | Giỏ lưu trong bảng `user_carts`, theo user ID lấy từ tài khoản xác thực |
| Đăng nhập | Gộp giỏ session vào giỏ tài khoản, sau khi commit mới trừ phần đã gộp khỏi session |
| Trùng mẫu và màu | Cộng số lượng; các màu khác nhau là các dòng riêng |
| Vượt giới hạn khi gộp | Ưu tiên giỏ đã lưu, tối đa 20 dòng và 10 xe mỗi sản phẩm tính cả các màu; có thông báo trên giao diện |
| Đăng xuất | Xóa cookie xác thực và hủy session; giỏ tài khoản trong database được giữ |
| Đặt hàng từ giỏ | Chỉ trừ số lượng/màu đã mua; cập nhật giỏ và tạo đơn trong cùng transaction |
| Mua ngay | Không thay đổi giỏ tài khoản |
| Xóa tài khoản | Xóa giỏ đã lưu cùng dữ liệu riêng của tài khoản |
| Tab cũ sau khi đổi tài khoản | Kiểm tra `X-Cart-Owner`, từ chối ghi nhầm với HTTP 409 và tải lại giỏ đúng tài khoản |

Giỏ chỉ lưu mã xe, mã màu, số lượng và slug; giá/tồn kho lấy lại từ catalogue. Thêm vào giỏ không giữ trước tồn kho. Sản phẩm bị xóa được loại khi đọc/kiểm tra; sản phẩm ngừng bán vẫn có thể được hiển thị là không khả dụng. Mua hàng vẫn kiểm tra giá, số lượng và tồn kho trên server.

## Môi trường kiểm tra

- Ứng dụng chính cổng 8080 đã áp dụng migration tạo bảng `user_carts` và chạy lại.
- Kiểm tra API và trình duyệt chạy bằng cùng bản JAR trên cổng 8082 với **database MariaDB tạm riêng**, tạo từ SQL setup hiện tại.
- Tài khoản `cartqa.a` và `cartqa.b`, sản phẩm và đơn hàng thử đều thuộc database tạm. Không tạo/sửa đơn của người dùng trong database chính.
- Giới hạn tần suất đăng nhập được tắt **chỉ trong tiến trình thử cổng 8082** để chạy nhiều lần đăng nhập liên tiếp. Ứng dụng chính giữ cấu hình giới hạn tần suất hiện có.
- Kiểm tra restart dừng và khởi động lại tiến trình thử trên cùng database, dùng lại cookie JWT để đọc giỏ sau restart.

## Kết quả

| Nhóm | Kết quả |
|---|---|
| Kiểm tra đơn vị/controller/luồng xóa tài khoản liên quan | 127 trường hợp: **121 đạt, 6 bỏ qua theo điều kiện có sẵn**, không thất bại/lỗi |
| Kiểm tra API với MariaDB thật | **24/24 đạt** |
| Kiểm tra giao diện bằng Edge headless | **6/6 đạt**, không có lỗi JavaScript |
| Build JAR và kiểm tra cú pháp JavaScript | Đạt |

Các luồng đã kiểm tra:

1. Thêm giỏ vãng lai, đăng nhập và gộp giỏ; slug do server xác định.
2. Đăng xuất: giỏ vãng lai mới trống; đăng nhập lại khôi phục giỏ tài khoản.
3. Phiên trình duyệt mới đọc được cùng giỏ đã lưu; cập nhật số lượng và xóa dòng được lưu lại.
4. Đổi từ tài khoản A sang B không nhìn thấy giỏ A; tham số `userId` không đọc được giỏ người khác.
5. Đăng nhập thất bại không làm mất giỏ vãng lai; đăng nhập lặp không cộng giỏ thêm lần nữa.
6. Gộp khác màu, giới hạn tổng 10 xe/mẫu và 20 dòng; trả thông báo khi phải giới hạn.
7. Đặt hàng thành công trừ đúng phần đã mua; Mua ngay giữ nguyên giỏ; đặt hàng bị từ chối giữ giỏ.
8. Tạo trigger chỉ trong database thử để cố ý làm lỗi ghi `user_carts`: đơn, tồn kho và sổ kho đều rollback, giỏ không đổi.
9. Giỏ vãng lai chỉ bị trừ sau khi transaction đặt đơn commit.
10. Hai yêu cầu đăng nhập đồng thời không gộp trùng một giỏ session; hai lần ghi đầu tiên đồng thời chỉ tạo một giỏ tài khoản.
11. Giỏ tài khoản còn nguyên sau restart ứng dụng.
12. Trình duyệt: gộp qua form đăng nhập, có thông báo; tăng số lượng, đăng xuất/đăng nhập lại, xóa dòng và tải lại đều đúng. Tab A cũ sau khi đăng nhập B bị chặn ghi nhầm và giỏ B không đổi.

Ảnh kiểm tra trên database tạm: [giỏ khôi phục sau đăng nhập](../screenshots/cart-20261202/01-cart-restored-after-login.png).

## Cài trên database đang có

Chạy `App/database/update_user_carts.sql` trước khi chạy bản mới; file chạy lặp được và không reset dữ liệu. Database cài mới dùng `setup_ebike_database.sql` đã có bảng này. Không chạy lại SQL setup trên database đang dùng.

Giỏ session đã mất do đăng xuất ở phiên bản cũ không được phục hồi từ database, vì trước đó chưa được lưu theo tài khoản. Quy tắc lưu bền áp dụng cho giỏ được thêm/gộp bằng phiên bản mới. Việc PUT toàn bộ giỏ vẫn theo nguyên tắc lần ghi sau cùng của cùng tài khoản; không tự cộng hai bản chỉnh sửa độc lập từ hai thiết bị.
