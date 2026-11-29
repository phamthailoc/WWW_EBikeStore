-- Accent-insensitive shop search: products.search_text holds the name and description in lower case with the accents removed (đ written as d).
-- The application fills it for every product it saves, and at startup for every row where it is still NULL, so this file only adds the column.
-- Changes the table structure. Safe to run more than once.
-- Apply with: mysql -u root -p ebike_db < update_products_search_text.sql

ALTER TABLE products ADD COLUMN IF NOT EXISTS search_text LONGTEXT NULL;

-- The default brand of a specification is the store brand (it was a competitor name). Existing rows keep their brand.
ALTER TABLE product_specifications ALTER COLUMN brand SET DEFAULT 'KINETIC';
