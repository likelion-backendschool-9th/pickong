CREATE INDEX ix_collection_purchases_created_at ON collection_purchases (created_at);

CREATE INDEX ix_collection_purchases_refunded_updated
    ON collection_purchases (updated_at)
    WHERE status = 'REFUNDED';

CREATE INDEX ix_payments_collection_open
    ON payments (updated_at DESC)
    WHERE purpose = 'COLLECTION' AND status IN ('APPROVING', 'APPROVED');
