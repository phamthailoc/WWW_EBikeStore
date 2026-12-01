-- Existing databases: persistent carts for signed-in accounts. Does not reset data.
USE ebike_db;
CREATE TABLE IF NOT EXISTS user_carts (
    user_id BIGINT PRIMARY KEY,
    items_json LONGTEXT NOT NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_carts_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
