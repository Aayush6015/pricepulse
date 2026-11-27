
-- application users
CREATE TABLE users(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_users_email UNIQUE (email)
);

-- user-defined constraints
CREATE TABLE user_containers(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT us_user_container_name UNIQUE (user_id,name),
    CONSTRAINT fk_container_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- global canonical products
CREATE TABLE canonical_products(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    canonical_name VARCHAR(255) NOT NULL,
    category VARCHAR(64) NOT NULL,
    brand VARCHAR(100),
    variant_fingerprint VARCHAR(255),
    title_embedding JSON,
    lowest_current_price DECIMAL(10,2),
    best_listing_id BIGINT NULL,
    moving_avg_90 DECIMAL (10,2),
    active_watcher_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_canonical_category (category) 
);

-- store listings (individual canonical urls per store)
CREATE TABLE store_listings(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    canonical_product_id BIGINT NOT NULL,
    store_name VARCHAR(32) NOT NULL,
    external_item_id VARCHAR(128) NOT NULL,
    canonical_url VARCHAR(512) NOT NULL,
    current_price DECIMAL(10,2),
    in_stock BOOLEAN NOT NULL DEFAULT TRUE,
    polling_tier VARCHAR(64) NOT NULL DEFAULT 'FAST',
    last_checked_at TIMESTAMP NULL,
    next_check_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_store_external_data UNIQUE (store_name,external_item_id),
    CONSTRAINT fk_listings_canonical FOREIGN KEY (canonical_product_id) REFERENCES canonical_products(id) ON DELETE CASCADE,
    INDEX idx_listings_poll_due (next_check_at),
    INDEX idx_listings_canonical_price (canonical_product_id, in_stock, current_price)
);

-- user container subscriptions
CREATE TABLE container_items(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    container_id BIGINT NOT NULL,
    canonical_product_id BIGINT NOT NULL,
    target_price DECIMAL(10,2) NOT NULL,
    alert_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_container_canonical_product UNIQUE (container_id,canonical_product_id),
    CONSTRAINT fk_items_container FOREIGN KEY (container_id) REFERENCES user_containers(id) ON DELETE CASCADE,
    CONSTRAINT fk_items_canonical FOREIGN KEY (canonical_product_id) REFERENCES canonical_products(id) ON DELETE CASCADE
);

-- immutable time-series price snapshots
CREATE TABLE price_history(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    store_listing_id BIGINT NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    in_stock BOOLEAN NOT NULL DEFAULT TRUE,
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_history_listing FOREIGN KEY (store_listing_id) REFERENCES store_listings(id) ON DELETE CASCADE,
    INDEX idx_history_listing_time (store_listing_id,recorded_at DESC)
);



