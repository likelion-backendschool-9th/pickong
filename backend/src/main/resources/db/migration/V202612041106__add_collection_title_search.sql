-- 컬렉션 검색(#368). 제목 자모 분해 생성 컬럼.
-- 장소 이름(V202612040923, place_name_jamo)과 같은 규칙이지만, 모듈마다 함수를 따로 둡니다.
-- 함수 이름이 장소 전용이라 collection 컬럼이 place 마이그레이션의 함수에 묶이지 않게 하기 위해서입니다.
-- 초성 컬럼은 #410에서 추가합니다. 인덱스는 속도 측정(#370) 뒤에 둡니다.
--
-- lower()는 로케일 때문에 STABLE이라 생성 컬럼에 바로 넣을 수 없어 IMMUTABLE 함수로 고정합니다.
-- 공백은 지웁니다(성수 카페 투어 = 성수카페투어). 검색어도 같은 함수로 정규화합니다(CollectionSearchQueryAdapter).

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE FUNCTION collection_title_jamo(value text) RETURNS text
    LANGUAGE sql
    IMMUTABLE
    PARALLEL SAFE
    STRICT
AS $$
    SELECT regexp_replace(normalize(lower(value), NFKD), '\s+', '', 'g')
$$;

ALTER TABLE collections
    ADD COLUMN title_jamo TEXT GENERATED ALWAYS AS (collection_title_jamo(title)) STORED;
