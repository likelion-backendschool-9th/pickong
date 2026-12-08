CREATE INDEX ix_collections_admin_created
    ON collections (created_at DESC, id DESC) WHERE deleted_at IS NULL;

CREATE INDEX ix_collection_purchases_admin_collection ON collection_purchases (collection_id);
