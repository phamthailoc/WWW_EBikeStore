# Kiểm tra tích hợp Loc vào develop — 02/12/2026

## Bản tích hợp

- Nhánh local: `integration/loc-into-develop-20261202`.
- Điểm đầu develop: `4ba2fb15923040b78153bae44342bfd363ee7ba4` (7 commit riêng).
- Nhánh Loc được ghép: `a3725412d86b677f60bd4b26925b73a4092b4d10` (12 commit riêng, gồm 10 commit tiếng Anh đã duyệt).
- Giữ lịch sử cả hai nhánh bằng merge; không force-push lên develop.
- Chưa push hoặc thay đổi nhánh develop trên GitHub. Bản làm việc chính vẫn ở Loc.

## Cách xử lý xung đột

| File | Kết quả |
|---|---|
| `flow.js` | Giữ yêu thích và luồng dịch vụ của Loc. Không khôi phục so sánh xe đã được yêu cầu bỏ; bản sửa xóa mục so sánh của develop không còn áp dụng cho giao diện đã bỏ tính năng này. |
| `flow.html` | Giữ phiên bản tài nguyên mới, chatbot và menu khách hàng của Loc. |
| `layout.html` | Kết hợp header/footer chung với menu tài khoản, chuông thông báo, chatbot và footer liên hệ mới. Giữ tìm kiếm về `/products`, bổ sung role/nút đăng xuất cho workspace nhân viên. Liên hệ tiếp tục tới footer theo thiết kế đã duyệt. |
| `login.html`, `signup.html` | Dùng header/footer chung của develop, giữ gộp giỏ khi đăng nhập và chatbot của Loc. |
| `workspace.html` | Dùng header/footer chung cho các vai trò, giữ sidebar nhân viên và menu 5 mục của khách hàng. |

Tìm kiếm theo từng từ, danh mục và thương hiệu của develop được giữ nguyên. SQL giữ ngày khuyến mãi tương đối và chú thích cảnh báo xóa dữ liệu, đồng thời bổ sung schema giỏ hàng, điện thoại và xác minh mua nhiều xe của Loc.

## Lỗi phát hiện và sửa khi kiểm thử toàn bộ

- Việt hóa 9 thông báo lỗi cập nhật đơn/giao nhận còn sót khi khôi phục luồng main; không thay đổi quy tắc xử lý đơn.
- Cập nhật 2 test controller còn kỳ vọng menu 8 mục/trang tổng quan cũ theo thiết kế menu 5 mục và chuyển hướng tới đơn hàng đã được duyệt.

## Kết quả cuối

| Kiểm tra | Kết quả |
|---|---|
| Maven `verify` | Thành công: tổng 3.944 test, 3.623 đạt, 0 lỗi, 321 bỏ qua theo điều kiện. Log local: `App/target/integration-verify.log`. |
| Giỏ hàng trên database thật dành riêng cho QA | 24 tình huống đạt: session/database, gộp khi đăng nhập, đổi tài khoản, giới hạn giỏ, rollback đơn/kho/giỏ khi lỗi, đồng thời và khởi động lại. |
| Cảnh báo mua nhiều xe qua API | 15 tình huống đạt: cộng nhiều mẫu/cùng tài khoản hoặc SĐT, loại đơn hủy và quá 24 giờ, không chặn mua, quyền Manager và ghi nhận xác minh riêng. |
| VNPay trên bản ghép | Tạo đơn và URL Sandbox có chữ ký thành công. Không chuyển tới VNPay hoặc thanh toán lại trong lượt tích hợp này. |
| Trình duyệt: trang đã ghép | 13 nhóm kiểm tra đạt: 6 trang công khai có đúng một header/footer, chatbot đóng/mở, tìm kiếm đảo từ/danh mục/thương hiệu, đăng nhập khách và Manager, điện thoại hồ sơ, đăng xuất và tính năng so sánh vẫn được bỏ. |
| Trình duyệt: mua nhiều xe | 6 tình huống đạt: cảnh báo từ 5 xe, giảm về 4 thì ẩn, vẫn cho tiếp tục đặt; xác minh không đổi đơn/thanh toán; hiển thị người xác minh; tài khoản chỉ xem không có nút xác minh. |
| Trình duyệt: bảng thanh toán | 5 kiểm tra đạt: không tràn ngang ở 1920, 1440, 1024, 390px; đủ thông tin/nút thao tác; bộ lọc VNPay hoạt động. |
| Database | 3 script cập nhật chạy lặp hai lần không lỗi trên DB QA; khuyến mãi mẫu của develop đang trong thời hạn. |
| Mã nguồn | Không còn conflict marker; kiểm tra cú pháp JS và `git diff --check` đạt. |

## Phạm vi và giới hạn

- Runtime QA chạy riêng cổng 8082, sử dụng database có tên tự sinh với tiền tố `ebike_cartqa_`. Không nạp lại SQL setup hoặc tạo đơn trong database chính.
- Database và tiến trình QA được dọn sau kiểm tra; ứng dụng chính cổng 8080 giữ nguyên.
- Rate limit chỉ tắt trên runtime QA để chạy các lượt đăng nhập liên tục. Cấu hình chính không đổi.
- `.env` dùng kiểm tra chỉ nằm local và được Git bỏ qua; không đưa giá trị khóa vào báo cáo.
- 321 test theo điều kiện không được coi là đã chạy. Kiểm tra trình duyệt nêu trên dùng Playwright/Edge; không khẳng định toàn bộ suite Selenium đã chạy.
- Không kiểm tra lại IPN công khai, thanh toán ngân hàng đầu-cuối hoặc Gemini gọi thật trong lượt tích hợp này.

## Ảnh bản ghép

- [Đơn hàng Manager dùng layout chung](../screenshots/integration-develop-20261202/manager-orders.png)
- [Bảng thanh toán desktop](../screenshots/integration-develop-20261202/payments-desktop.png)
- [Bảng thanh toán mobile](../screenshots/integration-develop-20261202/payments-mobile.png)
- [Cảnh báo khách chọn 5 xe](../screenshots/integration-develop-20261202/buyer-five-vehicles.png)
- [Ghi nhận xác minh Manager](../screenshots/integration-develop-20261202/manager-verified.png)
