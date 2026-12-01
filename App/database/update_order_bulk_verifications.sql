-- Staff confirmation for advisory bulk-purchase warnings. No restriction on purchases.
USE ebike_db;
CREATE INDEX IF NOT EXISTS idx_orders_bulk_created ON orders(created_at);
CREATE TABLE IF NOT EXISTS order_bulk_verifications (
    order_id BIGINT PRIMARY KEY,
    batch_key VARCHAR(64) NOT NULL,
    verified_by VARCHAR(100) NOT NULL,
    verified_at DATETIME NOT NULL,
    CONSTRAINT fk_bulk_verification_order FOREIGN KEY (order_id) REFERENCES orders(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
