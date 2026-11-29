-- Một file duy nhất cho mọi thay đổi DB của đợt sửa lỗi QA (B1b, B7, B10), áp lên DB đang chạy (vd. ebike_db).
-- Gộp đúng ba file: update_otp_requester_key.sql, update_products_search_text.sql, update_products_motorbike_category.sql.
-- Không có USE / DROP: chọn DB trên dòng lệnh. Chạy lại nhiều lần vẫn an toàn (IF NOT EXISTS, khớp theo slug).
-- Chạy TRƯỚC khi khởi động bản mới (app dùng ddl-auto=validate, thiếu cột products.search_text thì không khởi động được):
--   mysql -u root -p ebike_db < backend/database/update_qa_fixes.sql
-- Nhớ đặt thêm biến môi trường APP_ORDER_EMAIL_OTP_HMAC_SECRET cho profile prod.

-- 1. B1b — giới hạn gửi lại OTP theo người gửi (requester_key = HMAC của IP, không lưu IP gốc).
--    Mã OTP đang chờ lúc triển khai sẽ hết hiệu lực vì OTP giờ lưu bằng HMAC.
ALTER TABLE order_email_verification_sessions ADD COLUMN IF NOT EXISTS requester_key VARCHAR(64) NULL AFTER email;
CREATE INDEX IF NOT EXISTS idx_order_email_verification_email_requester ON order_email_verification_sessions (email, requester_key, created_at DESC);

-- 2. B7 — tìm kiếm không dấu: products.search_text (tên + mô tả, bỏ dấu, chữ thường).
--    Ứng dụng tự điền và làm mới cột này lúc khởi động, nên ở đây chỉ thêm cột.
ALTER TABLE products ADD COLUMN IF NOT EXISTS search_text LONGTEXT NULL;
--    Hãng mặc định của thông số là hãng của cửa hàng (trước là tên hãng khác). Dòng cũ giữ nguyên hãng.
ALTER TABLE product_specifications ALTER COLUMN brand SET DEFAULT 'KINETIC';

-- 3. B10 (M-05, quyết định D8) — 8 mẫu DIBAO là xe máy điện (35-45 km/h, 1000-1550 W): chuyển sang danh mục "Xe máy điện"
--    (tạo nếu chưa có) và bỏ "có bàn đạp" khỏi mô tả. Danh mục "Xe đạp điện" vẫn giữ.
INSERT INTO categories(name, slug, description, is_active)
SELECT 'Xe máy điện', 'xe-may-dien', 'Xe máy điện chạy trên 25 km/h hoặc trên 250 W.', 1
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE slug = 'xe-may-dien' OR name = 'Xe máy điện');

UPDATE products
SET category_id = (SELECT id FROM categories WHERE slug = 'xe-may-dien'),
    description = REPLACE(description, 'là mẫu xe đạp điện có bàn đạp của DIBAO', 'là mẫu xe sử dụng động cơ điện của DIBAO')
WHERE slug IN ('kinetic-amy', 'kinetic-ella', 'kinetic-queen', 'kinetic-ryan', 'kinetic-s-one', 'kinetic-keva', 'kinetic-mxs', 'kinetic-rosa');
