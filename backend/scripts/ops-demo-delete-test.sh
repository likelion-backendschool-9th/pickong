#!/usr/bin/env bash
# 데모 삭제 스크립트(ops-demo-delete.sql) 상황별 검증. 운영 DB가 아니라 임시 PostGIS 컨테이너에서만 돌림
#
#   bash backend/scripts/ops-demo-delete-test.sh
#
# 흐름: 임시 DB → 마이그레이션 → 관리자 1명 → 데모 시드 → 추가 시드 → 상황 추가 → 삭제 실행 → 결과 확인
# 상황마다 시드 직후 덤프로 되돌린 뒤 시작함. 끝나면 컨테이너를 지움
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
migrations="$here/../src/main/resources/db/migration"
name="ops-demo-delete-test-$$"
work="$(mktemp -d)"
trap 'docker rm -f "$name" >/dev/null 2>&1 || true; rm -rf "$work"' EXIT

docker run -d --rm --name "$name" -e POSTGRES_USER=pickong -e POSTGRES_PASSWORD=test -e POSTGRES_DB=pickong \
  postgis/postgis:16-3.5 >/dev/null
# 공식 이미지는 초기화 후 한 번 재시작함. 준비 완료 로그가 두 번 나올 때까지 기다림
until [ "$(docker logs "$name" 2>&1 | grep -c 'ready to accept connections')" -ge 2 ]; do sleep 1; done

sql() { docker exec -i "$name" psql -X -q -v ON_ERROR_STOP=1 -U pickong -d pickong "$@"; }
val() { sql -At -c "$1"; }

# 마이그레이션은 Flyway처럼 버전 순서대로, 파일마다 한 트랜잭션으로 적용함
for f in $(ls "$migrations" | grep '^V.*\.sql$' | sort -t_ -k1,1V); do
  sql -1 < "$migrations/$f" >/dev/null
done
sql -c "INSERT INTO admins (username, password_hash, role, status) VALUES ('test-admin', 'x', 'SUPER_ADMIN', 'ACTIVE')" >/dev/null
count_rows() {
  sql -At <<'SQL'
SELECT string_agg(format('%s=%s', t, (xpath('/row/c/text()',
       query_to_xml(format('SELECT count(*) AS c FROM %I', t), false, true, '')))[1]::text), E'\n' ORDER BY t)
  FROM (SELECT tablename AS t FROM pg_tables
         WHERE schemaname = 'public' AND tablename NOT LIKE 'flyway%' AND tablename <> 'spatial_ref_sys') x;
SQL
}
count_rows > "$work/before-seed.txt"
sql < "$here/ops-demo-seed.sql" >/dev/null
# 추가 시드까지 넣은 상태에서 삭제를 검증함
sql < "$here/ops-demo-seed-extra.sql" >/dev/null
docker exec "$name" pg_dump -U pickong -Fc pickong > "$work/seeded.dump"

reset() {
  docker exec "$name" psql -q -U pickong -d postgres -c "DROP DATABASE pickong WITH (FORCE)" >/dev/null
  docker exec -i "$name" pg_restore -U pickong -d postgres --create < "$work/seeded.dump" 2>/dev/null || true
}
# 삭제 실행: $1=apply $2=detach. 출력은 $work/out 에 남김
run_delete() {
  sql -v apply="$1" -v detach="$2" -f - < "$here/ops-demo-delete.sql" > "$work/out" 2>&1
}
pass=0
ok() { echo "통과: $1"; pass=$((pass + 1)); }
fail() { echo "실패: $1"; cat "$work/out"; exit 1; }
real_user() { val "INSERT INTO users (username) VALUES ('real_user') RETURNING id"; }
demo_user() { val "SELECT user_id FROM user_social_accounts WHERE provider_id LIKE 'seed-kakao-%' ORDER BY user_id LIMIT 1"; }

# 1. 실제 회원 참조 없음: 전부 지우고 시드 전과 행 수가 같아야됨
reset
run_delete 1 0 || fail "참조 없음 삭제"
count_rows | diff "$work/before-seed.txt" - > "$work/diff.txt" || { cat "$work/diff.txt"; fail "참조 없음: 시드 전과 행 수가 다름"; }
ok "참조 없음이면 전부 지우고 시드 전 행 수로 돌아감"

# 2. 실제 회원이 데모 장소를 저장하고 자기 컬렉션과 버전 스냅샷에 담음
reset
r=$(real_user)
sql <<SQL >/dev/null
WITH dp AS (SELECT p.id FROM places p WHERE p.owner_id = $(demo_user) ORDER BY p.id LIMIT 1),
sp AS (INSERT INTO saved_places (user_id, place_id, source_type) SELECT $r, id, 'SEARCH' FROM dp RETURNING id, place_id),
c AS (INSERT INTO collections (owner_id, title) VALUES ($r, '실제 컬렉션') RETURNING id)
INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) SELECT c.id, sp.id, sp.place_id, 0 FROM c, sp;
WITH v AS (
  INSERT INTO collection_versions (collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint)
  SELECT (SELECT id FROM collections WHERE owner_id = $r), 1, title, 1, pin_color, fingerprint_version, content_fingerprint
    FROM collection_versions ORDER BY id LIMIT 1 RETURNING id)
INSERT INTO collection_version_places (version_id, place_id, place_public_id, position, place_name, location, category)
SELECT v.id, p.id, p.public_id, 0, p.name, p.location, coalesce(p.category, 'ETC')
  FROM v, places p WHERE p.id = (SELECT place_id FROM saved_places WHERE user_id = $r);
SQL
run_delete 1 0 && fail "LINK 기본 실행이 멈추지 않음"
grep -q "(LINK)" "$work/out" || fail "LINK 사유가 출력되지 않음"
[ "$(val "SELECT count(*) FROM users")" -gt 1 ] || fail "LINK 멈춤인데 지워짐"
ok "실제 데이터가 데모 장소를 담으면 기본은 멈추고 아무것도 안 지움"
run_delete 1 1 || fail "detach 실행"
[ "$(val "SELECT count(*) FROM saved_places WHERE user_id = $r")" = 1 ] || fail "detach: 실제 저장 장소가 지워짐"
[ "$(val "SELECT count(*) FROM collection_places cp JOIN collections c ON c.id = cp.collection_id WHERE c.owner_id = $r")" = 1 ] || fail "detach: 실제 컬렉션 장소가 지워짐"
[ "$(val "SELECT count(*) FROM collection_version_places vp JOIN collection_versions v ON v.id = vp.version_id JOIN collections c ON c.id = v.collection_id WHERE c.owner_id = $r")" = 1 ] || fail "detach: 실제 스냅샷이 지워짐"
[ "$(val "SELECT owner_id IS NULL FROM places WHERE id = (SELECT place_id FROM saved_places WHERE user_id = $r)")" = t ] || fail "detach: 장소 소유자가 비워지지 않음"
[ "$(val "SELECT count(*) FROM users WHERE id <> $r")" = 0 ] || fail "detach: 데모 회원이 남음"
ok "detach 면 실제 저장 장소, 컬렉션, 스냅샷은 그대로이고 그 장소만 소유자 없이 남음"

# 3. 실제 회원이 데모 회원을 팔로우함
reset
r=$(real_user)
sql -c "INSERT INTO follows (follower_id, followee_id) VALUES ($r, $(demo_user))" >/dev/null
run_delete 1 1 && fail "팔로우가 있는데 멈추지 않음"
grep -q "(ACTIVITY)" "$work/out" || fail "ACTIVITY 사유가 출력되지 않음"
ok "실제 회원이 데모 회원을 팔로우하면 detach 여도 멈춤"

# 4. 실제 회원이 데모 컬렉션을 신고함
reset
r=$(real_user)
sql -c "INSERT INTO reports (reporter_id, target_type, target_id, reason)
        SELECT $r, 'COLLECTION', id, 'ETC' FROM collections WHERE owner_id = $(demo_user) ORDER BY id LIMIT 1" >/dev/null
[ "$(val "SELECT count(*) FROM reports WHERE reporter_id = $r")" = 1 ] || fail "신고 상황을 만들지 못함"
run_delete 1 1 && fail "데모 컬렉션 신고가 있는데 멈추지 않음"
grep -q "(ACTIVITY)" "$work/out" || fail "ACTIVITY 사유가 출력되지 않음"
[ "$(val "SELECT count(*) FROM reports WHERE reporter_id = $r")" = 1 ] || fail "실제 회원 신고가 지워짐"
ok "실제 회원이 데모 컬렉션을 신고하면 멈추고 신고는 그대로"

# 5. 실제 회원이 데모 컬렉션을 결제함
reset
r=$(real_user)
sql <<SQL >/dev/null
WITH src AS (SELECT * FROM collection_purchases ORDER BY id LIMIT 1),
pay AS (
  INSERT INTO payments SELECT (json_populate_record(p, json_build_object(
         'id', nextval(pg_get_serial_sequence('payments', 'id')), 'user_id', $r,
         'order_id', 'real-order-1', 'payment_key', 'real-key-1')::json)).*
    FROM payments p WHERE p.id = (SELECT payment_id FROM src) RETURNING id)
INSERT INTO collection_purchases SELECT (json_populate_record(c, json_build_object(
       'id', nextval(pg_get_serial_sequence('collection_purchases', 'id')), 'user_id', $r,
       'payment_id', (SELECT id FROM pay))::json)).*
  FROM collection_purchases c WHERE c.id = (SELECT id FROM src);
SQL
run_delete 1 1 && fail "결제가 있는데 멈추지 않음"
grep -q "(PAYMENT)" "$work/out" || fail "PAYMENT 사유가 출력되지 않음"
ok "실제 회원이 데모 컬렉션을 결제하면 detach 여도 멈춤"

# 6. 시드 이후 Gemini 호출이 늘어남: Gemini 집계는 남기고 도보 집계만 지워야됨
reset
sql -c "UPDATE api_usage_months SET call_count = call_count + 1, updated_at = now() WHERE api_id = 'gemini'" \
    -c "UPDATE api_usage_days SET call_count = call_count + 1 WHERE api_id = 'gemini'" >/dev/null
run_delete 1 0 || fail "API 사용량 상황 삭제"
[ "$(val "SELECT call_count FROM api_usage_months WHERE api_id = 'gemini'")" = 12 ] || fail "늘어난 Gemini 집계가 바뀜"
[ "$(val "SELECT count(*) FROM api_usage_months WHERE api_id = 'kakao-walk'")" = 0 ] || fail "도보 집계가 남음"
ok "시드 이후 바뀐 API 집계는 남기고 그대로인 집계만 지움"

echo "전체 ${pass}건 통과"
