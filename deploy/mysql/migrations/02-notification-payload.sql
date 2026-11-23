-- Run once when upgrading a database created before payload became TEXT.
ALTER TABLE notification_db.notifications MODIFY COLUMN payload TEXT NOT NULL;
