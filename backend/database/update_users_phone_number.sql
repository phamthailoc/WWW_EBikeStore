-- Existing databases: optional contact number used to prefill checkout.
-- Safe to run again; does not change existing users or orders.
USE ebike_db;
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone_number VARCHAR(20) NULL AFTER last_name;
