ALTER TABLE alert_notifications
    ADD COLUMN is_read BOOLEAN NOT NULL DEFAULT FALSE AFTER delivery_status;