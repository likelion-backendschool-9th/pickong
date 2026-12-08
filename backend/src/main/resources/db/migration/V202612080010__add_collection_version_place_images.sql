-- 판매 버전 장소의 대표 사진 보존 (#352 후속). 구매 당시 places.image_url · image_media_id를 복사합니다.
-- 기존 버전 행은 사진 없이(NULL) 남습니다. 열 추가는 행 트리거(추가만 허용)를 거치지 않습니다.
ALTER TABLE collection_version_places
    ADD COLUMN image_url TEXT,
    ADD COLUMN image_media_id BIGINT;

-- 구매자가 본 사진 파일의 미디어 행을 지우지 못하게 막습니다 (관리자 사진 정리 기능이 생겨도 보존).
ALTER TABLE collection_version_places
    ADD CONSTRAINT fk_collection_version_places_image_media
        FOREIGN KEY (image_media_id) REFERENCES media_files (id) ON DELETE RESTRICT;

CREATE INDEX ix_collection_version_places_image_media
    ON collection_version_places (image_media_id) WHERE image_media_id IS NOT NULL;
