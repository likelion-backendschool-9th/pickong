-- 남이 공유한 내 장소(CUSTOM)를 가져오면, 가져온 회원 소유의 비공개 복제본을 만들어 저장합니다 (#509).
-- 원래 게시물 · 원래 장소가 지워지거나 볼 수 없게 돼도 가져온 장소는 남습니다.

-- 복제본이 어느 장소에서 왔는지. 같은 원본을 두 번 가져오면 복제본을 다시 씁니다.
-- 장소는 soft delete라 원본 행이 지워지지 않지만, 혹시 지워지면 연결만 끊습니다.
ALTER TABLE places
    ADD COLUMN copied_from_place_id BIGINT REFERENCES places (id) ON DELETE SET NULL;

-- 회원당 원본 하나에 살아 있는 복제본 하나. 동시에 두 번 저장해도 DB가 막습니다.
-- 복제본을 지우면(deleted_at) 다시 가져올 때 새로 만듭니다.
CREATE UNIQUE INDEX uk_places_owner_copied_from
    ON places (owner_id, copied_from_place_id)
    WHERE copied_from_place_id IS NOT NULL AND deleted_at IS NULL;

-- 이전 데이터 보정: 이 변경 전에 남의 내 장소를 원본 그대로 저장한 행을 복제본으로 옮깁니다.
-- 그대로 두면 원래 게시물이 지워지거나 비공개가 될 때 사라지고, 다시 저장하면 같은 장소가 두 번 저장됩니다.
-- 지워진 원본은 이미 저장 목록에 나오지 않으므로 옮기지 않습니다.
-- 1. 회원 · 원본마다 복제본을 하나씩 만듭니다. 이름 · 주소 · 지역 · 위치 · 카테고리 · 설명만 복사합니다
--    (CUSTOM 장소에는 사진 · 전화 · 영업시간이 없습니다. 개인 사진은 저장 장소 사진입니다).
INSERT INTO places (
    source_type, visibility, owner_id, copied_from_place_id,
    name, address, region, country_code, location, category, description, created_at, updated_at
)
SELECT 'CUSTOM', 'PRIVATE', t.user_id, p.id,
       p.name, p.address, p.region, p.country_code, p.location, p.category, p.description, now(), now()
  FROM (SELECT DISTINCT s.user_id, s.place_id
          FROM saved_places s
          JOIN places o ON o.id = s.place_id
         WHERE o.source_type = 'CUSTOM'
           AND o.owner_id IS DISTINCT FROM s.user_id
           AND o.deleted_at IS NULL) t
  JOIN places p ON p.id = t.place_id
 ORDER BY t.user_id, p.id;

-- 2. 저장 장소가 복제본을 가리키게 합니다. 출처 · 메모 · 방문 상태 · 사진은 저장 장소 행에 있어 그대로입니다.
UPDATE saved_places s
   SET place_id = c.id
  FROM places c
 WHERE c.owner_id = s.user_id
   AND c.copied_from_place_id = s.place_id
   AND c.deleted_at IS NULL;

-- 3. 그 저장 장소를 담은 컬렉션 구성 장소도 맞춥니다(collection_places.place_id는 저장 장소에서 복사한 값).
--    판매 버전 스냅샷(collection_version_places)은 구매 당시 기록이라 바꾸지 않습니다.
UPDATE collection_places cp
   SET place_id = s.place_id
  FROM saved_places s
  JOIN places c ON c.id = s.place_id AND c.copied_from_place_id IS NOT NULL
 WHERE s.id = cp.saved_place_id
   AND cp.place_id = c.copied_from_place_id;
