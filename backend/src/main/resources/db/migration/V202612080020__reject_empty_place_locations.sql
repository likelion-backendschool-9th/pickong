-- 빈 점(POINT EMPTY) 좌표를 막습니다 (#352 후속). NOT NULL로는 막히지 않고, 미리보기 · 판매 장소 수에 섞일 수 있습니다.
-- 새로 쓰는 행은 바로 검사하고, 기존 행은 빈 좌표가 하나도 없을 때만 검증합니다.
-- 있으면 배포를 멈추지 않고 NOT VALID로 두며, 조회 쪽 조건(collection_public_place_count 등)이 그 행을 뺍니다.
ALTER TABLE places
    ADD CONSTRAINT ck_places_location_not_empty CHECK (NOT ST_IsEmpty(location::geometry)) NOT VALID;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM places WHERE ST_IsEmpty(location::geometry)) THEN
        ALTER TABLE places VALIDATE CONSTRAINT ck_places_location_not_empty;
    END IF;
END;
$$;

-- 판매 자격(공개 적격 장소 3곳)과 판매 잠금에서 빈 좌표 장소를 뺍니다. 조건 외에는 V202612040933과 같습니다.
CREATE OR REPLACE FUNCTION collection_public_place_count(target BIGINT) RETURNS INTEGER
LANGUAGE sql STABLE AS $$
    SELECT count(DISTINCT p.id)::INTEGER
      FROM collection_places cp JOIN places p ON p.id = cp.place_id
     WHERE cp.collection_id = target AND p.deleted_at IS NULL AND p.visibility = 'PUBLIC'
       AND NOT ST_IsEmpty(p.location::geometry)
$$;

CREATE OR REPLACE FUNCTION collection_lock_public_places(target BIGINT) RETURNS INTEGER
LANGUAGE sql VOLATILE AS $$
    SELECT count(DISTINCT id)::INTEGER
      FROM (SELECT p.id FROM collection_places cp JOIN places p ON p.id = cp.place_id
             WHERE cp.collection_id = target AND p.deleted_at IS NULL AND p.visibility = 'PUBLIC'
               AND NOT ST_IsEmpty(p.location::geometry)
             ORDER BY p.id FOR SHARE OF p NOWAIT) eligible
$$;
