-- 컬렉션 제목 초성 검색(#410). 장소 이름(V202612040923, place_name_choseong)과 같은 규칙의 초성 생성 컬럼과 인덱스.
-- 장소 함수를 쓰지 않고 컬렉션 전용 함수를 둡니다. collection 컬럼이 place 마이그레이션의 함수에 묶이지 않게 하기 위해서입니다
-- (V202612041106의 collection_title_jamo와 같은 이유).

-- 자모 분해(collection_title_jamo, 공백 제거)에서 중성 U+1161–U+1175, 종성 U+11A8–U+11C2를 지웁니다.
-- 초성(U+1100–U+1112)과 그 외 문자는 남깁니다. 키보드로 친 단독 자음(ㅅ)도 NFKD로 같은 초성 문자가 됩니다.
-- 함수 안의 함수 호출은 스키마를 붙입니다. search_path가 빈 세션(pg_restore 등)에서도 생성 컬럼을 계산하기 위해서입니다.
CREATE FUNCTION collection_title_choseong(value text) RETURNS text
    LANGUAGE sql
    IMMUTABLE
    PARALLEL SAFE
    STRICT
AS $$
    SELECT regexp_replace(public.collection_title_jamo(value), U&'[\1161-\1175\11A8-\11C2]', '', 'g')
$$;

ALTER TABLE collections
    ADD COLUMN title_choseong TEXT GENERATED ALWAYS AS (collection_title_choseong(title)) STORED;

-- 초성만 친 검색어(ㅅㅅㅋㅍ)는 이 컬럼과 LIKE로 비교합니다(CollectionSearchQueryAdapter).
-- 장소 초성 검색(ix_places_name_choseong_trgm, #370)과 같은 구조라 처음부터 인덱스를 둡니다.
-- 검색어가 3글자보다 짧으면 인덱스를 쓰지 못합니다.
CREATE INDEX ix_collections_title_choseong_trgm ON collections USING gin (title_choseong gin_trgm_ops);
