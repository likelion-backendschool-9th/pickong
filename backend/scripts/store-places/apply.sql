-- 상가(상권)정보 CSV 적재 (#455). prepare.sql과 CSV(\copy)로 채운 store_rows를 SYSTEM · PUBLIC 장소로 넣습니다.
-- 외부 참조(place_external_refs, provider 'SBIZ' = 소상공인시장진흥공단, external_id = 상가업소번호)가 이미 있는 상가는
-- 건너뛰므로 여러 번 실행해도 같은 장소가 두 번 생기지 않습니다. 이미 넣은 장소의 이름 · 주소는 고치지 않습니다.
DROP TABLE IF EXISTS pg_temp.store_candidates, pg_temp.store_new;

-- 넣을 수 있는 행: 변환표에 있는 업종이고, 상가업소번호 · 상호명이 있고, 좌표가 대한민국 범위 안인 행.
-- 같은 상가업소번호가 여러 번 나오면(파일을 겹쳐 넣은 경우) 하나만 씁니다.
-- 지역(region)은 행정동 이름을 동네 이름으로 줄입니다: 성수2가3동 → 성수동, 역삼1동 → 역삼동, 잠실본동 → 잠실동 (mock과 같은 규칙).
CREATE TEMP TABLE store_candidates AS
SELECT DISTINCT ON (btrim(r.biz_id))
       btrim(r.biz_id) AS biz_id,
       concat_ws(' ', btrim(r.name), nullif(btrim(r.branch), '')) AS name,
       coalesce(nullif(btrim(r.road_address), ''), nullif(btrim(r.jibun_address), '')) AS address,
       nullif(regexp_replace(btrim(r.adong_name), '(\d+가)?(\d+|본)?동$', '동'), '') AS region,
       m.category,
       nullif(btrim(r.small_name), '') AS description,
       c.lat,
       c.lng
  FROM store_rows r
  JOIN store_category_codes m ON m.code = btrim(r.small_code)
 CROSS JOIN LATERAL (
       SELECT CASE WHEN btrim(r.lat) ~ '^\d+(\.\d+)?$' THEN btrim(r.lat)::double precision END AS lat,
              CASE WHEN btrim(r.lng) ~ '^\d+(\.\d+)?$' THEN btrim(r.lng)::double precision END AS lng
       ) c
 WHERE btrim(r.biz_id) <> ''
   AND btrim(r.name) <> ''
   AND c.lat BETWEEN 33 AND 39
   AND c.lng BETWEEN 124 AND 132
 ORDER BY btrim(r.biz_id);

-- 아직 넣지 않은 상가. 공개 id를 미리 정해 두고, 그 id로 새 장소와 외부 참조를 잇습니다.
CREATE TEMP TABLE store_new AS
SELECT gen_random_uuid() AS public_id, c.*
  FROM store_candidates c
 WHERE NOT EXISTS (
       SELECT 1 FROM place_external_refs e
        WHERE e.provider = 'SBIZ' AND e.external_id = c.biz_id
       );

INSERT INTO places (public_id, name, address, location, category, source_type, visibility, region, description)
SELECT n.public_id, n.name, n.address,
       ST_SetSRID(ST_MakePoint(n.lng, n.lat), 4326)::geography,
       n.category, 'SYSTEM', 'PUBLIC', n.region, n.description
  FROM store_new n;

INSERT INTO place_external_refs (place_id, provider, external_id)
SELECT p.id, 'SBIZ', n.biz_id
  FROM store_new n
  JOIN places p ON p.public_id = n.public_id;

-- 결과: CSV 행 수 · 넣을 수 있는 상가 수 · 이번에 새로 넣은 수, 그리고 카테고리별 새로 넣은 수
SELECT (SELECT count(*) FROM store_rows) AS csv_rows,
       (SELECT count(*) FROM store_candidates) AS loadable,
       (SELECT count(*) FROM store_new) AS added;

SELECT category, count(*) AS added
  FROM store_new
 GROUP BY category
 ORDER BY category;
