-- 내 지도 카테고리 칩 설정 (#294 · #295). 회원 × 카테고리마다 보이기 여부와 순서를 둡니다.
-- 카테고리 목록이 있는 place가 가집니다(핀 색 설정 user_category_pin_colors와 같음). 엔티티만 user에 있고 테이블은 없었습니다.

-- 칩 기본값: 회원이 저장한 설정이 없을 때 보일 카테고리와 순서. NULL이면 기본으로 숨깁니다.
-- 카테고리 목록과 기본값을 코드가 아니라 이 표 한 곳에 둡니다(기본 핀 색과 같음). 프론트 FILTER_CATEGORIES와 같은 7개입니다.
ALTER TABLE place_categories
    ADD COLUMN default_chip_position SMALLINT,
    ADD CONSTRAINT uk_place_categories_default_chip_position UNIQUE (default_chip_position),
    ADD CONSTRAINT ck_place_categories_default_chip_position CHECK (default_chip_position >= 0);

UPDATE place_categories
   SET default_chip_position = CASE code
       WHEN 'CAFE' THEN 0
       WHEN 'RESTAURANT' THEN 1
       WHEN 'SHOP' THEN 2
       WHEN 'PARK' THEN 3
       WHEN 'PHOTO_SPOT' THEN 4
       WHEN 'EXHIBITION' THEN 5
       WHEN 'STREET' THEN 6
   END;

-- 행이 하나도 없으면 저장한 적이 없는 것이라 place_categories 기본값을 씁니다.
-- 숨긴 칩도 is_visible = false 행으로 남겨, ‘모두 숨김’과 ‘저장 안 함’을 구분합니다.
-- 순서를 한꺼번에 바꾸는 중간에 (user_id, position)이 겹칠 수 있어 UNIQUE는 커밋 때 확인합니다(DEFERRABLE).
-- 탈퇴(익명화)해도 users 행은 남으므로 CASCADE 대신 place가 탈퇴 이벤트로 지웁니다(핀 색 설정과 같음).
CREATE TABLE user_map_category_settings (
    user_id    BIGINT      NOT NULL,
    category   VARCHAR(20) NOT NULL,
    is_visible BOOLEAN     DEFAULT TRUE NOT NULL,
    position   SMALLINT    NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT now() NOT NULL,
    CONSTRAINT pk_user_map_category_settings PRIMARY KEY (user_id, category),
    CONSTRAINT fk_user_map_category_settings_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_map_category_settings_category FOREIGN KEY (category) REFERENCES place_categories (code),
    CONSTRAINT uk_user_map_category_settings_position UNIQUE (user_id, position) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_user_map_category_settings_position CHECK (position >= 0)
);
