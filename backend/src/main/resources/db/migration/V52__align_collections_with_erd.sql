-- collections를 ERD(erdcloud collections)에 맞춥니다 (#283).
-- V19는 이전 JPA 엔티티를 기준으로 만들어 ERD와 달랐습니다. 이미 적용된 V19는 고치지 않고 여기서 바꿉니다.
--
--   V19                                   ERD (이 마이그레이션 후)
--   user_id                               owner_id
--   title VARCHAR(100)                    title VARCHAR(50)  (넘는 값은 50자로 자름)
--   visibility VARCHAR(20) 기본 PUBLIC     visibility VARCHAR(10) 기본 PRIVATE
--   is_listed 기본 FALSE                   is_listed 기본 TRUE
--   pin_style VARCHAR(20) 기본 LIME        pin_color VARCHAR(10) 기본 GREEN
--   (없음)                                 pin_icon VARCHAR(30)
--   cover_image_url TEXT                  cover_media_id BIGINT → media_files (기존 주소 값은 버림)
--   is_pinned                             (없음, 삭제)
--
-- 기존 행의 값(공개 범위 · 노출 · 핀 색)은 바꾸지 않고 기본값만 바꿉니다.

ALTER TABLE collections RENAME COLUMN user_id TO owner_id;
ALTER TABLE collections RENAME CONSTRAINT collections_user_id_fkey TO collections_owner_id_fkey;
ALTER INDEX ix_collections_user_created RENAME TO ix_collections_owner_created;

ALTER TABLE collections ALTER COLUMN title TYPE VARCHAR(50) USING left(title, 50);

ALTER TABLE collections ALTER COLUMN visibility TYPE VARCHAR(10);
ALTER TABLE collections ALTER COLUMN visibility SET DEFAULT 'PRIVATE';

ALTER TABLE collections ALTER COLUMN is_listed SET DEFAULT TRUE;

ALTER TABLE collections DROP CONSTRAINT ck_collections_pin_style;
ALTER TABLE collections RENAME COLUMN pin_style TO pin_color;
ALTER TABLE collections ALTER COLUMN pin_color TYPE VARCHAR(10);
ALTER TABLE collections ALTER COLUMN pin_color SET DEFAULT 'GREEN';
-- 값 목록은 ERD에 없어 프론트 PinColor와 같은 값으로 둡니다
ALTER TABLE collections ADD CONSTRAINT ck_collections_pin_color CHECK (pin_color IN ('LIME', 'GREEN', 'BROWN'));

ALTER TABLE collections ADD COLUMN pin_icon VARCHAR(30);

-- 표지: 없으면 첫 장소 사진 (조회에서 계산)
ALTER TABLE collections DROP COLUMN cover_image_url;
ALTER TABLE collections ADD COLUMN cover_media_id BIGINT REFERENCES media_files (id);

ALTER TABLE collections DROP COLUMN is_pinned;

COMMENT ON COLUMN collections.public_id IS 'UNIQUE. 외부 링크·공유용 (URL에는 id 대신 이 값 사용)';
COMMENT ON COLUMN collections.is_listed IS '유료컨텐츠 올려놓고 이것을 노출시킬지 말지 지정';
COMMENT ON COLUMN collections.price IS 'NULL=무료, 500~50000, 100원 단위, PUBLIC만. 크리에이터가 변경 가능(기존 구매자는 추가 금액 없음)';
COMMENT ON COLUMN collections.cover_media_id IS '없으면 첫 장소 이미지';
COMMENT ON COLUMN collections.hidden_at IS '관리자가 숨김(HIDE_CONTENT). NULL = 보임. 구매자는 구매한 버전을 계속 봄';
