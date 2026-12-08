CREATE INDEX idx_canonical_dormant_cleanup
    ON canonical_products (active_watcher_count, updated_at);

CREATE INDEX idx_price_history_recorded_at
    ON price_history (recorded_at);