#!/usr/bin/env bash
# 기본 데모 시드 위에 발표용 추가 데이터(유료 컬렉션 매출·정산, VOC, 신고, 활동)를 넣습니다. ops-demo-seed.sh 를 먼저 실행해야 합니다. CONFIRM=ops-demo-extra 가 없으면 실행하지 않습니다.
#
#   CONFIRM=ops-demo-extra bash backend/scripts/ops-demo-seed-extra.sh
#
# 기본 compose 파일은 compose.prod.yml 입니다. 다른 파일이면 COMPOSE_FILE 로 바꿉니다.
# DB 이름과 사용자는 DB_NAME, DB_USER 로 바꿉니다. 기본은 pickong / pickong 입니다.
set -euo pipefail

if [ "${CONFIRM:-}" != "ops-demo-extra" ]; then
  echo "이 스크립트는 기존 데모 회원에 글, 구매, 환불, 정산, VOC, 신고 데이터를 추가합니다." >&2
  echo "실행하려면 CONFIRM=ops-demo-extra 를 붙여 주세요." >&2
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
  < "$here/ops-demo-seed-extra.sql"
