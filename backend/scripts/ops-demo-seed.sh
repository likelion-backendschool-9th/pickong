#!/usr/bin/env bash
# 운영 데모 시드를 DB에 넣습니다. CONFIRM=ops-demo 가 없으면 실행하지 않습니다.
#
#   CONFIRM=ops-demo bash backend/scripts/ops-demo-seed.sh
#
# 기본 compose 파일은 compose.prod.yml 입니다. 다른 파일이면 COMPOSE_FILE 로 바꿉니다.
# DB 이름과 사용자는 DB_NAME, DB_USER 로 바꿉니다. 기본은 pickong / pickong 입니다.
set -euo pipefail

if [ "${CONFIRM:-}" != "ops-demo" ]; then
  echo "이 스크립트는 데모 회원 50명과 글, 구매, 환불, 정산 이력을 DB에 넣습니다." >&2
  echo "실행하려면 CONFIRM=ops-demo 를 붙여 주세요." >&2
  exit 1
fi

here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
compose_file="${COMPOSE_FILE:-compose.prod.yml}"
db_user="${DB_USER:-pickong}"
db_name="${DB_NAME:-pickong}"

cd "$root"
docker compose -f "$compose_file" exec -T db \
  psql -X -q -v ON_ERROR_STOP=1 -U "$db_user" -d "$db_name" -f - \
  < "$here/ops-demo-seed.sql"
