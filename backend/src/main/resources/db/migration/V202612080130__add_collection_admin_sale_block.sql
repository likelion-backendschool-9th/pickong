ALTER TABLE collections ADD COLUMN sale_blocked_at TIMESTAMPTZ;

ALTER TABLE collections ADD CONSTRAINT ck_collections_admin_sale_block
    CHECK (sale_blocked_at IS NULL OR NOT sale_enabled);
