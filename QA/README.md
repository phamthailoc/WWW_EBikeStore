# Tài liệu kiểm thử

Toàn bộ tài liệu và ảnh kiểm thử được tập trung tại thư mục `QA/` ở gốc dự án.

```text
QA/
├── reports/       # Báo cáo tổng thể và báo cáo từng chức năng
├── screenshots/   # Ảnh minh chứng, chia theo chức năng và ngày kiểm tra
├── tools/         # Công cụ kiểm thử API, OTP và SMTP
├── KE_HOACH_SUA_LOI.md
├── TIEN_DO_SUA_LOI.md
├── findings.md
└── queue.md
```

## Báo cáo

- [Báo cáo kiểm thử tổng thể](reports/BAO_CAO_KIEM_THU.md)
- [Giỏ hàng tài khoản và khách vãng lai](reports/KIEM_TRA_GIO_HANG.md)
- [Thanh toán VNPay](reports/KIEM_TRA_VNPAY_2026-12-02.md)
- [Cảnh báo mua nhiều xe](reports/KIEM_TRA_CANH_BAO_MUA_NHIEU_XE.md)
- [Giao diện thanh toán Manager](reports/KIEM_TRA_BANG_THANH_TOAN.md)
- [Giao diện tài khoản Admin](reports/KIEM_TRA_BANG_TAI_KHOAN_ADMIN.md)
- [Chatbot, menu câu hỏi và ô nhập tự giãn](reports/KIEM_TRA_CHATBOT_CHUYEN_DONG.md)
- [Tích hợp Loc vào develop](reports/KIEM_TRA_TICH_HOP_DEVELOP_2026-12-02.md)

Ảnh được liên kết trực tiếp trong từng báo cáo và lưu tại [`screenshots/`](screenshots/).

## Kế hoạch và công cụ

- [Kế hoạch sửa lỗi](KE_HOACH_SUA_LOI.md)
- [Tiến độ sửa lỗi](TIEN_DO_SUA_LOI.md)
- [Ghi nhận kiểm thử](findings.md)
- [`tools/`](tools/): các công cụ kiểm thử hiện có. Thư đã thu từ SMTP giả được Git bỏ qua vì có thể chứa OTP và thông tin thử.

`App/target/` chứa kết quả build, script và log chạy tạm; đây không phải nơi lưu báo cáo kiểm thử chính thức. Không còn thư mục `App/QA/`.

- [Yêu cầu đăng nhập trước thanh toán](reports/KIEM_TRA_DANG_NHAP_THANH_TOAN.md)
