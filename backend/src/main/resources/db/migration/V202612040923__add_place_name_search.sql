-- 지도 장소 검색(#366). 자모 분해 · 초성 생성 컬럼.
-- 인덱스는 속도 측정(#370) 뒤에 둡니다.
--
-- lower()는 로케일 때문에 STABLE이라 생성 컬럼에 바로 넣을 수 없습니다.
-- 데이터베이스 로케일은 바꾸지 않으므로 함수를 IMMUTABLE로 고정합니다.
-- 검색어도 같은 함수로 정규화합니다(MapPlaceSearchQueryAdapter).

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 중성 U+1161–U+1175, 종성 U+11A8–U+11C2. 초성(U+1100–U+1112)과 그 외 문자는 남깁니다.
-- NFKD라 키보드로 친 단독 자음(ㅅ)과 음절을 분해한 초성이 같은 문자가 됩니다.
-- 공백은 지웁니다. 장소 이름은 대부분 붙여 쓰지만(한국맥도날드강남2호점) 검색어는 띄어 쓰기 때문입니다(맥도날드 강남).
-- 함수 안의 함수 호출은 스키마를 붙입니다. pg_restore 등 search_path가 빈 세션에서도 생성 컬럼을 계산하기 위해서입니다.
CREATE FUNCTION place_name_jamo(value text) RETURNS text
    LANGUAGE sql
    IMMUTABLE
    PARALLEL SAFE
    STRICT
AS $$
    SELECT regexp_replace(normalize(lower(value), NFKD), '\s+', '', 'g')
$$;

CREATE FUNCTION place_name_choseong(value text) RETURNS text
    LANGUAGE sql
    IMMUTABLE
    PARALLEL SAFE
    STRICT
AS $$
    SELECT regexp_replace(public.place_name_jamo(value), U&'[\1161-\1175\11A8-\11C2]', '', 'g')
$$;

ALTER TABLE places
    ADD COLUMN name_jamo TEXT GENERATED ALWAYS AS (place_name_jamo(name)) STORED,
    ADD COLUMN name_choseong TEXT GENERATED ALWAYS AS (place_name_choseong(name)) STORED;
