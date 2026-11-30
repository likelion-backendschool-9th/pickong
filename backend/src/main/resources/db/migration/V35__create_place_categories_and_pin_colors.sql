-- 지도 핀 색상 설정 (place 모듈 소유, GET/PUT /me/pin-colors). ERD: ★ 새 테이블 — 지도 핀 색상 설정 · 2026-11-30

-- 장소 카테고리 마스터. 카테고리 목록과 SYSTEM 장소 핀의 기본 색은 여기 한 곳에만 둡니다.
-- places.category는 이 표를 FK로 가리킵니다 (아래). user_map_category_settings는 아직 테이블이 없습니다.
CREATE TABLE place_categories (
    code              VARCHAR(20) NOT NULL,
    name              VARCHAR(20) NOT NULL,
    default_pin_color VARCHAR(10) NOT NULL,
    CONSTRAINT pk_place_categories PRIMARY KEY (code),
    CONSTRAINT ck_place_categories_default_pin_color CHECK (default_pin_color IN (
        'ORANGE', 'BROWN', 'PINK', 'PURPLE', 'MAGENTA', 'TEAL', 'GREEN', 'INDIGO', 'SLATE', 'GRAY'))
);

-- 카테고리 전체값 (ERD 메모)과 기본 색 (place_category_mapping.md 10.2)
INSERT INTO place_categories (code, name, default_pin_color) VALUES
    ('CAFE', '카페', 'BROWN'),
    ('RESTAURANT', '식당', 'ORANGE'),
    ('PHOTO_SPOT', '사진 명소', 'MAGENTA'),
    ('SHOP', '소품샵', 'PINK'),
    ('EXHIBITION', '전시', 'PURPLE'),
    ('STREET', '거리', 'SLATE'),
    ('PARK', '공원·산책', 'GREEN'),
    ('ATTRACTION', '명소', 'TEAL'),
    ('STATION', '역', 'INDIGO'),
    ('ETC', '기타', 'GRAY');

-- FK를 걸기 전에 기존 장소의 카테고리를 마스터에 맞춰, 목록 밖 값 때문에 이 마이그레이션이 실패하지 않게 합니다.
-- 1) 대소문자 · 앞뒤 공백만 다른 값은 그 코드로 바로잡습니다 (예: ' cafe' → 'CAFE').
UPDATE places p
   SET category = c.code
  FROM place_categories c
 WHERE p.category <> c.code
   AND upper(btrim(p.category)) = c.code;

-- 2) 그래도 목록에 없는 값은 기타(ETC)로 바꿉니다. 장소는 지우거나 숨기지 않습니다. ETC는 V9의 기본값입니다.
UPDATE places
   SET category = 'ETC'
 WHERE category NOT IN (SELECT code FROM place_categories);

-- 장소의 카테고리는 마스터에 있는 값만. 기본값 'ETC'(V9)는 그대로입니다.
ALTER TABLE places
    ADD CONSTRAINT fk_places_category FOREIGN KEY (category) REFERENCES place_categories (code);

-- 시스템 탭: 회원 × 카테고리 → SYSTEM 장소 핀 색. 행이 없으면 place_categories.default_pin_color
CREATE TABLE user_category_pin_colors (
    user_id    BIGINT      NOT NULL REFERENCES users (id),
    category   VARCHAR(20) NOT NULL REFERENCES place_categories (code),
    pin_color  VARCHAR(10) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_user_category_pin_colors PRIMARY KEY (user_id, category),
    CONSTRAINT ck_user_category_pin_colors_color CHECK (pin_color IN (
        'ORANGE', 'BROWN', 'PINK', 'PURPLE', 'MAGENTA', 'TEAL', 'GREEN', 'INDIGO', 'SLATE', 'GRAY'))
);

-- 커스텀 탭: 회원 × 방문 상태 → 저장 핀 색. 행이 없으면 WANT_TO_GO는 LIME, VISITED는 WHITE (코드 규칙)
CREATE TABLE user_saved_pin_colors (
    user_id      BIGINT      NOT NULL REFERENCES users (id),
    visit_status VARCHAR(10) NOT NULL,
    pin_color    VARCHAR(10) NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_user_saved_pin_colors PRIMARY KEY (user_id, visit_status),
    CONSTRAINT ck_user_saved_pin_colors_status CHECK (visit_status IN ('WANT_TO_GO', 'VISITED')),
    CONSTRAINT ck_user_saved_pin_colors_color CHECK (pin_color IN (
        'LIME', 'WHITE', 'AMBER', 'FOREST', 'ROSE', 'VIOLET', 'NAVY', 'INK'))
);
