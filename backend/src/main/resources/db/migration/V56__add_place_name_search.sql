-- 지도 장소 검색(#366). 자모 분해 · 초성 생성 컬럼.
-- 인덱스는 속도 측정(#370) 뒤에 둡니다. V54는 없고 V55는 일정 테이블이라 V56입니다.
--
-- lower()는 로케일 때문에 STABLE이라 생성 컬럼에 바로 넣을 수 없습니다.
-- 데이터베이스 로케일은 바꾸지 않으므로 함수를 IMMUTABLE로 고정합니다.
-- 검색어도 같은 함수로 정규화합니다(MapPlaceSearchQueryAdapter).

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 중성 U+1161–U+1175, 종성 U+11A8–U+11C2. 초성(U+1100–U+1112)과 그 외 문자는 남깁니다.
-- NFKD라 키보드로 친 단독 자음(ㅅ)과 음절을 분해한 초성이 같은 문자가 됩니다.
CREATE FUNCTION place_name_jamo(value text) RETURNS text
    LANGUAGE sql
    IMMUTABLE
    PARALLEL SAFE
    STRICT
AS $$
    SELECT normalize(lower(value), NFKD)
$$;

CREATE FUNCTION place_name_choseong(value text) RETURNS text
    LANGUAGE sql
    IMMUTABLE
    PARALLEL SAFE
    STRICT
AS $$
    SELECT regexp_replace(place_name_jamo(value), U&'[\1161-\1175\11A8-\11C2]', '', 'g')
$$;

ALTER TABLE places
    ADD COLUMN name_jamo TEXT GENERATED ALWAYS AS (place_name_jamo(name)) STORED,
    ADD COLUMN name_choseong TEXT GENERATED ALWAYS AS (place_name_choseong(name)) STORED;
