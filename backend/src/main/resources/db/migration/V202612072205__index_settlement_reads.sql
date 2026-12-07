CREATE INDEX ix_creator_settlements_status_period
    ON creator_settlements (status, period_year DESC, period_month DESC, id DESC);
CREATE INDEX ix_collection_purchases_seller_created
    ON collection_purchases (seller_id, created_at DESC, id DESC);
CREATE INDEX ix_collection_purchases_settlement_created
    ON collection_purchases (settlement_id, created_at DESC, id DESC) WHERE settlement_id IS NOT NULL;
