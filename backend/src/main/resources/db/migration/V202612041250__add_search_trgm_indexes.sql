-- 검색 속도 개선(#370). 검색 조건마다 trigram GIN 인덱스를 둡니다.
--
-- 인덱스는 연산자 조건(LIKE, <%)에만 쓰입니다. 각 검색 SQL이 strpos · word_similarity(...) >= ? 대신
-- LIKE · <%로 비교하는 것과 짝입니다. 식 인덱스는 SQL의 비교식과 글자까지 같아야 쓰입니다.
-- 검색어가 3글자(자모 분해 컬럼은 자모 3자, 한글 1음절)보다 짧으면 인덱스를 쓰지 못합니다.
--
-- 사용자 검색(users.username)은 인덱스를 두지 않습니다. 회원 1,001명에서 p95 7.4ms 이하였습니다.

-- 장소 이름 검색 (MapPlaceSearchQueryAdapter): 포함 · 입력 도중 · 오타는 name_jamo, 초성만 친 검색어는 name_choseong
CREATE INDEX ix_places_name_jamo_trgm ON places USING gin (name_jamo gin_trgm_ops);
CREATE INDEX ix_places_name_choseong_trgm ON places USING gin (name_choseong gin_trgm_ops);

-- 컬렉션 제목 검색 (CollectionSearchQueryAdapter)
CREATE INDEX ix_collections_title_jamo_trgm ON collections USING gin (title_jamo gin_trgm_ops);

-- 게시물 키워드 검색 (FeedSearchQueryAdapter): 본문 · 텍스트 항목 · 사진 한마디는 소문자로,
-- 게시물 장소 이름은 소문자 + 공백 제거로 비교합니다.
CREATE INDEX ix_feeds_content_trgm ON feeds USING gin (lower(content) gin_trgm_ops);
CREATE INDEX ix_feed_notes_content_trgm ON feed_notes USING gin (lower(content) gin_trgm_ops);
CREATE INDEX ix_feed_photos_caption_trgm ON feed_photos USING gin (lower(caption) gin_trgm_ops);
CREATE INDEX ix_places_name_compact_trgm ON places USING gin (regexp_replace(lower(name), '\s+', '', 'g') gin_trgm_ops);
