-- 게시물 사진별 장소 (#214)
-- feed_photos.place_id: 사진마다 붙인 장소 (원본). feed_places: 그 장소들을 중복 없이 같이 저장해 지도 · 장소 저장 등 기존 조회가 그대로 씀
-- V34 · V35는 열린 PR(#238 · #254 · #242)이 쓰고 있어 V36

-- 1. 없는 장소를 가리키는 연결 정리 (FK를 걸려면 먼저 지워야 됨. 그동안 장소 검증이 없어 아무 id나 저장됐음)
DELETE FROM feed_places fp
WHERE NOT EXISTS (SELECT 1 FROM places p WHERE p.id = fp.place_id);

-- 2. 게시물 장소 → 장소 FK. 장소는 소프트 삭제만 해서 행이 지워지지 않음 (기본 RESTRICT로 실수로 지우는 것도 막음)
ALTER TABLE feed_places
    ADD CONSTRAINT fk_feed_places_place FOREIGN KEY (place_id) REFERENCES places (id);
-- 장소 쪽에서 게시물을 찾을 때와 FK 확인용
CREATE INDEX ix_feed_places_place_id ON feed_places (place_id);

-- 3. 사진별 장소. 장소를 안 붙인 사진은 NULL
ALTER TABLE feed_photos
    ADD COLUMN place_id BIGINT;
ALTER TABLE feed_photos
    ADD CONSTRAINT fk_feed_photos_place FOREIGN KEY (place_id) REFERENCES places (id);
CREATE INDEX ix_feed_photos_place_id ON feed_photos (place_id) WHERE place_id IS NOT NULL;

-- 4. 장소가 하나뿐인 기존 게시물은 모든 사진에 그 장소를 채움
--    (지금까지 응답이 "장소가 1개면 모든 사진의 장소"로 보여 줬으므로 화면이 그대로 유지됨. 2개 이상이면 어느 사진인지 알 수 없어 비워 둠)
UPDATE feed_photos ph
SET place_id = one.place_id
FROM (SELECT feed_id, min(place_id) AS place_id
      FROM feed_places
      GROUP BY feed_id
      HAVING count(*) = 1) one
WHERE ph.feed_id = one.feed_id;
