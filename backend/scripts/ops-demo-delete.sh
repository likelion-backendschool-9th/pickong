#!/usr/bin/env bash
# 운영 데모 시드를 DB에서 지웁니다. 기본은 미리 보기이고, CONFIRM=ops-demo-delete 가 있을 때만 지웁니다.
#
#   bash backend/scripts/ops-demo-delete.sh                              (미리 보기, 아무것도 지우지 않음)
#   CONFIRM=ops-demo-delete bash backend/scripts/ops-demo-delete.sh      (실제 삭제)
#   REAL_LINKS=detach CONFIRM=ops-demo-delete bash backend/scripts/ops-demo-delete.sh  (실제 데이터가 담은 데모 장소는 남김)
#
# 실제 회원이 데모 데이터를 참조하면 목록을 보여 주고 멈춥니다. 정리한 뒤 미리 보기부터 다시 실행합니다.
# 종류별 처리는 ops-demo-delete.sql 머리말을 봅니다.
#
# 기본 compose 파일은 compose.prod.yml 입니다. 다른 파일이면 COMPOSE_FILE 로 바꿉니다.
# DB 이름과 사용자는 DB_NAME, DB_USER 로 바꿉니다. 기본은 pickong / pickong 입니다.
# 지우기 전에 DB 백업을 받으세요(ops-demo-delete.sql 머리말 참고).
set -euo pipefail

apply=0
if [ "${CONFIRM:-}" = "ops-demo-delete" ]; then
  apply=1
else
  echo "미리 보기로 실행합니다. 실제로 지우려면 CONFIRM=ops-demo-delete 를 붙여 주세요." >&2
fi
detach=0
if [ "${REAL_LINKS:-}" = "detach" ]; then
  detach=1
fi

here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
compose_file="${COMPOSE_FILE:-compose.prod.yml}"
db_user="${DB_USER:-pickong}"
db_name="${DB_NAME:-pickong}"

cd "$root"
docker compose -f "$compose_file" exec -T db \
  psql -X -q -v ON_ERROR_STOP=1 -v apply="$apply" -v detach="$detach" -U "$db_user" -d "$db_name" -f - \
  < "$here/ops-demo-delete.sql"
