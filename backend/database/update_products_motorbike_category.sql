-- M-05 (decision D8): eight DIBAO models were filed under "Xe đạp điện" although their specification is an electric motorbike
-- (E_MOTORBIKE, 35-45 km/h, 1000-1550 W; above 25 km/h or 250 W it is not an electric bicycle). Move them to the category
-- "Xe máy điện" (created here if missing) and drop "có bàn đạp" (with pedals) from their descriptions. The category "Xe đạp điện" is kept for real e-bikes.
-- Data only; rows are matched by slug, so it is safe to run more than once, and safe to run before or after update_verified_electric_catalog.sql
-- (that file now files the same eight models under "Xe máy điện" too).
-- Apply with: mysql -u root -p ebike_db < update_products_motorbike_category.sql
INSERT INTO categories(name, slug, description, is_active)
SELECT 'Xe máy điện', 'xe-may-dien', 'Xe máy điện chạy trên 25 km/h hoặc trên 250 W.', 1
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE slug = 'xe-may-dien' OR name = 'Xe máy điện');

UPDATE products
SET category_id = (SELECT id FROM categories WHERE slug = 'xe-may-dien'),
    description = REPLACE(description, 'là mẫu xe đạp điện có bàn đạp của DIBAO', 'là mẫu xe sử dụng động cơ điện của DIBAO')
WHERE slug IN ('kinetic-amy', 'kinetic-ella', 'kinetic-queen', 'kinetic-ryan', 'kinetic-s-one', 'kinetic-keva', 'kinetic-mxs', 'kinetic-rosa');
