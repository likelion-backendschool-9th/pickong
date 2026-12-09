-- 내 컬렉션 순서 (#584). 내 컬렉션 목록 · 프로필 컬렉션 탭이 이 순서(sort_order, id)로 보입니다.
-- 1. 기존 컬렉션은 지금 보이던 순서(최근에 만든 순)대로 회원별 0부터 채워, 배포 뒤에도 보이는 순서가 그대로입니다.
-- 2. 새 컬렉션은 시퀀스 기본값을 받아 맨 아래에 붙습니다. 시퀀스는 모든 회원이 함께 쓰고 늘 커지기만 하므로,
--    순서 바꾸기(PUT /collections/reorder)가 그 회원의 컬렉션에 다시 매기는 번호(0 ~ 개수-1)보다 항상 큽니다.
--    회원의 컬렉션 수는 지금까지 만든 컬렉션 수보다 클 수 없고, 시퀀스는 그보다 큰 값에서 시작하기 때문입니다.
ALTER TABLE collections ADD COLUMN sort_order INTEGER;

UPDATE collections c
   SET sort_order = ranked.rn
  FROM (SELECT id, (ROW_NUMBER() OVER (PARTITION BY owner_id ORDER BY created_at DESC, id DESC) - 1)::INTEGER AS rn
          FROM collections) ranked
 WHERE ranked.id = c.id;

CREATE SEQUENCE collections_sort_order_seq AS INTEGER OWNED BY collections.sort_order;
SELECT setval('collections_sort_order_seq', (SELECT count(*) FROM collections) + 1, false);

ALTER TABLE collections
    ALTER COLUMN sort_order SET DEFAULT nextval('collections_sort_order_seq'),
    ALTER COLUMN sort_order SET NOT NULL;

CREATE INDEX ix_collections_owner_sort_order ON collections (owner_id, sort_order, id) WHERE deleted_at IS NULL;
