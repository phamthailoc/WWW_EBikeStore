# Kiểm tra chatbot: menu câu hỏi và icon động — 02/12/2026

- Thay dải câu hỏi tự trượt bằng nút icon danh sách trên header, ngay bên trái nút đóng chatbot. Menu mở xuống dưới header; bình thường ẩn và không chiếm diện tích hội thoại.
- Menu có 5 câu thường gặp do dự án chọn sẵn và 4 mẫu theo nhu cầu mua xe: đi làm, sinh viên, chở thêm người, đi chợ. Đây không phải thứ hạng được đo từ lịch sử sử dụng.
- Chọn câu chỉ điền vào ô nhập, tự đóng menu và focus ô chat; khách sửa rồi bấm Gửi mới phát sinh request. Mở lại luôn bắt đầu từ nhóm 5 câu thường gặp.
- Ô nhập tự tăng chiều cao theo nội dung (kể cả khi chọn câu mẫu), tối đa 160px hoặc 25% chiều cao màn hình; vượt giới hạn thì cuộn nội bộ. Xóa bớt nội dung hoặc gửi xong thì thu gọn lại.
- Có nút đóng; bấm ra ngoài hoặc Escape để ẩn menu. Escape khi menu đang mở chỉ đóng menu, không đóng cả chatbot. Giữ nguyên bản nháp khi đóng mà chưa chọn câu.
- Icon robot giữ hiệu ứng nổi nhẹ bên trong nút cố định, nháy mắt, anten phát tín hiệu và quầng sáng; tăng nhịp khi đang chờ câu trả lời. Dừng khi ẩn trang và tôn trọng `prefers-reduced-motion`.
- Build thành công, không lỗi cú pháp JavaScript; 20 nhóm kiểm tra Playwright/Edge đạt: menu ẩn mặc định, đúng 5+4 câu, không làm giảm chiều cao hội thoại, không tự gửi, chỉnh sửa trước gửi, đóng/bàn phím, giữ lịch sử, giảm chuyển động; thêm kiểm tra vị trí nút/menu, tự tăng/giảm chiều cao, giới hạn cuộn và thu gọn sau gửi ở 1440px và 390px.
- Phản hồi API được giả lập trong lượt kiểm tra UI này; không gọi Gemini hoặc thay đổi dữ liệu nghiệp vụ. Đối chiếu request xác nhận chỉ nút Gửi mới gửi đúng nội dung khách đã chỉnh sửa.

Ảnh: [Desktop](../screenshots/chat-suggestion-menu-20261202/1440-menu.png), [Mobile](../screenshots/chat-suggestion-menu-20261202/390-menu.png), [Câu mẫu trong ô nhập](../screenshots/chat-suggestion-menu-20261202/390-draft.png).

Ô nhập tự tăng chiều cao: [Desktop](../screenshots/chat-composer-20261202/1440-long.png), [Mobile](../screenshots/chat-composer-20261202/390-long.png).
