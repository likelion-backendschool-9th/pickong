ALTER TABLE collections
    ADD COLUMN sale_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_collections_paid_public CHECK (price IS NULL OR visibility = 'PUBLIC'),
    ADD CONSTRAINT ck_collections_enabled_paid CHECK (NOT sale_enabled OR price IS NOT NULL);

CREATE FUNCTION collection_public_place_count(target BIGINT) RETURNS INTEGER
LANGUAGE sql STABLE AS $$
    SELECT count(DISTINCT p.id)::INTEGER
      FROM collection_places cp JOIN places p ON p.id = cp.place_id
     WHERE cp.collection_id = target AND p.deleted_at IS NULL AND p.visibility = 'PUBLIC'
$$;

-- Collection writers already hold the collection row. Do not wait on a place mutation
-- that may be locking its affected collections in the opposite order.
CREATE FUNCTION collection_lock_public_places(target BIGINT) RETURNS INTEGER
LANGUAGE sql VOLATILE AS $$
    SELECT count(DISTINCT id)::INTEGER
      FROM (SELECT p.id FROM collection_places cp JOIN places p ON p.id = cp.place_id
             WHERE cp.collection_id = target AND p.deleted_at IS NULL AND p.visibility = 'PUBLIC'
             ORDER BY p.id FOR SHARE OF p NOWAIT) eligible
$$;

-- Collection-owned invalidation runs in the same database transaction as the source change.
-- Cover direct/bulk status writes as well as the application paths.
CREATE FUNCTION collection_pause_owner_sales() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE seller BIGINT;
BEGIN
    IF TG_TABLE_NAME = 'users' THEN
        seller := NEW.id;
    ELSE
        seller := NEW.user_id;
    END IF;
    PERFORM id FROM collections WHERE owner_id = seller AND sale_enabled ORDER BY id FOR UPDATE;
    UPDATE collections SET sale_enabled = FALSE WHERE owner_id = seller AND sale_enabled;
    RETURN NEW;
END;
$$;

CREATE TRIGGER collection_pause_inactive_member
AFTER UPDATE OF status ON users FOR EACH ROW
WHEN (OLD.status = 'ACTIVE' AND NEW.status <> 'ACTIVE')
EXECUTE FUNCTION collection_pause_owner_sales();

CREATE TRIGGER collection_pause_unapproved_creator
AFTER UPDATE OF status ON creators FOR EACH ROW
WHEN (OLD.status = 'APPROVED' AND NEW.status <> 'APPROVED')
EXECUTE FUNCTION collection_pause_owner_sales();

CREATE INDEX ix_collection_places_place_collection ON collection_places (place_id, collection_id);

CREATE FUNCTION collection_pause_sales_for_place() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE affected BIGINT[];
BEGIN
    -- Lock all matching collections, including a collection whose start is not yet committed.
    SELECT array_agg(id) INTO affected FROM (
        SELECT c.id FROM collections c
         WHERE EXISTS (SELECT 1 FROM collection_places cp WHERE cp.collection_id = c.id AND cp.place_id = NEW.id)
         ORDER BY c.id FOR UPDATE
    ) locked;
    -- A fresh statement sees other committed invalidations after the lock wait.
    UPDATE collections SET sale_enabled = FALSE
     WHERE id = ANY(affected) AND sale_enabled AND collection_public_place_count(id) < 3;
    RETURN NEW;
END;
$$;

CREATE TRIGGER collection_pause_unavailable_place
AFTER UPDATE OF visibility, deleted_at ON places FOR EACH ROW
WHEN (OLD.visibility = 'PUBLIC' AND OLD.deleted_at IS NULL
      AND (NEW.visibility <> 'PUBLIC' OR NEW.deleted_at IS NOT NULL))
EXECUTE FUNCTION collection_pause_sales_for_place();

CREATE FUNCTION collection_disable_hidden_or_deleted_sale() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.sale_enabled := FALSE;
    RETURN NEW;
END;
$$;

CREATE TRIGGER collection_disable_hidden_or_deleted_sale
BEFORE INSERT OR UPDATE ON collections FOR EACH ROW
WHEN (NEW.hidden_at IS NOT NULL OR NEW.deleted_at IS NOT NULL)
EXECUTE FUNCTION collection_disable_hidden_or_deleted_sale();
