# Database files

To start from nothing, `setup_ebike_database.sql` is the only file to run: it creates every table and the whole seed (bikes, showrooms, rules, the admin and manager accounts and the two Selenium accounts), with no CHECK constraints. The `update_*.sql` files are only for a database that already exists.

The application currently uses MariaDB. The canonical import file is `setup_ebike_database.sql` in this folder. Import it into HeidiSQL to create and seed `ebike_db`.

`setup_ebike_database.sql` is edited by hand and is the only definition of a fresh database. A schema or seed change goes in two places: this file, and a new `update_*.sql` (safe to run more than once) for databases that already exist. The reviewed electric catalog and image/color provenance are documented in `catalog/README.md`.

The application connects directly to the running MariaDB database `ebike_db`; it does not import SQL files at startup (Hibernate only validates the schema, `ddl-auto=validate`). The setup script recreates tables and seeds a fresh installation; do not reimport it into the existing database to start the application.

For the optional phone number in the customer profile, run `update_users_phone_number.sql` once before starting the updated application on an existing database. It can be rerun safely and keeps existing users and orders. Fresh installations already include this column in `setup_ebike_database.sql`.

For persistent account carts, run `update_user_carts.sql` on an existing database before starting the updated application. It creates `user_carts` without resetting data. Guest carts remain in HTTP sessions; signed-in carts are stored by user ID. Both additions are included in the fresh-install script.

For the advisory warning about buying at least five vehicles in 24 hours, run `update_order_bulk_verifications.sql`. It adds the staff-verification table and an index for the rolling-window query without changing existing orders. The fresh-install script includes both.

The PostgreSQL migration history and the Python scripts that used to generate the setup file from it were removed: they could not be run on the team's machines, so the generated file and its sources had drifted into three copies of the same schema. They remain in git history.
