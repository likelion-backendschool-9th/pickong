CREATE INDEX ix_collection_purchases_created_at ON collection_purchases (created_at);

CREATE INDEX ix_refunds_completed_at
    ON refunds (completed_at)
    WHERE status = 'COMPLETED';

CREATE INDEX ix_payments_collection_open
    ON payments (updated_at DESC)
    WHERE purpose = 'COLLECTION' AND status IN ('APPROVING', 'APPROVED');
