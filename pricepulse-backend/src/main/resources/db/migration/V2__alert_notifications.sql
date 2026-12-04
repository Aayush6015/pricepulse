CREATE TABLE alert_notifications (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    container_item_id BIGINT NOT NULL,
    store_listing_id BIGINT NOT NULL,
    recipient_email VARCHAR(255) NOT NULL,
    triggered_price DECIMAL(10,2) NOT NULL,
    target_price DECIMAL(10,2) NOT NULL,
    channel VARCHAR(32) NOT NULL DEFAULT 'LOG',
    delivery_status VARCHAR(32) NOT NULL DEFAULT 'SENT',
    sent_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_alert_container_item FOREIGN KEY (container_item_id) REFERENCES container_items(id) ON DELETE CASCADE,
    CONSTRAINT fk_alert_store_listing FOREIGN KEY (store_listing_id) REFERENCES store_listings(id) ON DELETE CASCADE,
    INDEX idx_alert_item_sent (container_item_id, sent_at DESC)
);

