#!/bin/bash
set -eu

mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" --protocol=socket <<EOSQL
CREATE DATABASE IF NOT EXISTS identity_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS driver_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS trip_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS matching_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS payment_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS notification_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'identity_user'@'%' IDENTIFIED BY '${IDENTITY_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'driver_user'@'%' IDENTIFIED BY '${DRIVER_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'trip_user'@'%' IDENTIFIED BY '${TRIP_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'matching_user'@'%' IDENTIFIED BY '${MATCHING_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'payment_user'@'%' IDENTIFIED BY '${PAYMENT_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'notification_user'@'%' IDENTIFIED BY '${NOTIFICATION_DB_PASSWORD}';

GRANT ALL PRIVILEGES ON identity_db.* TO 'identity_user'@'%';
GRANT ALL PRIVILEGES ON driver_db.* TO 'driver_user'@'%';
GRANT ALL PRIVILEGES ON trip_db.* TO 'trip_user'@'%';
GRANT ALL PRIVILEGES ON matching_db.* TO 'matching_user'@'%';
GRANT ALL PRIVILEGES ON payment_db.* TO 'payment_user'@'%';
GRANT ALL PRIVILEGES ON notification_db.* TO 'notification_user'@'%';
FLUSH PRIVILEGES;
EOSQL
