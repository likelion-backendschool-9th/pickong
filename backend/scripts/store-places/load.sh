#!/usr/bin/env bash
# 상가(상권)정보 CSV를 SYSTEM · PUBLIC 장소로 DB에 넣습니다 (#455).
#
# 사용 (저장소 루트에서):
#   bash backend/scripts/store-places/load.sh               # 저장소 루트의 *.csv 전부
#   bash backend/scripts/store-places/load.sh a.csv b.csv   # 고른 파일만
#
# DB에는 PostGIS 컨테이너 안의 psql로 접속합니다. 기본 컨테이너는 pickong-db-1(로컬 · 운영 compose 모두 이 이름)이고,
# DB_CONTAINER · DB_USER · DB_NAME으로 바꿀 수 있습니다. place_external_refs 마이그레이션이 적용된 DB여야 합니다.
#
# - 카테고리는 place_category_mapping.md 변환표를 따르고(prepare.sql), 표에 없는 업종은 넣지 않습니다.
# - 이미 넣은 상가(상가업소번호)는 건너뛰므로 여러 번 실행해도 됩니다.
# - 전체가 한 트랜잭션이라 중간에 실패하면 아무것도 바뀌지 않습니다.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../.." && pwd)"
container="${DB_CONTAINER:-pickong-db-1}"
db_user="${DB_USER:-pickong}"
db_name="${DB_NAME:-pickong}"

# 소상공인시장진흥공단 상가(상권)정보 CSV의 헤더. prepare.sql의 store_rows 열 순서와 같아야 합니다.
expected_header="상가업소번호,상호명,지점명,상권업종대분류코드,상권업종대분류명,상권업종중분류코드,상권업종중분류명,상권업종소분류코드,상권업종소분류명,표준산업분류코드,표준산업분류명,시도코드,시도명,시군구코드,시군구명,행정동코드,행정동명,법정동코드,법정동명,지번코드,대지구분코드,대지구분명,지번본번지,지번부번지,지번주소,도로명코드,도로명,건물본번지,건물부번지,건물관리번호,건물명,도로명주소,구우편번호,신우편번호,동정보,층정보,호정보,경도,위도"

if [ "$#" -gt 0 ]; then
  files=("$@")
else
  shopt -s nullglob
  files=("$root"/*.csv)
  shopt -u nullglob
fi
[ "${#files[@]}" -gt 0 ] || { echo "넣을 CSV가 없습니다. 파일 경로를 넘겨 주세요." >&2; exit 1; }

# 열 순서가 다른 CSV를 넣으면 값이 엉뚱한 열에 들어가므로, 헤더가 정확히 같은 파일만 받습니다.
for file in "${files[@]}"; do
  [ -f "$file" ] || { echo "파일이 없습니다: $file" >&2; exit 1; }
  header="$(head -n 1 "$file")"
  header="${header#$'\xEF\xBB\xBF'}"
  header="${header%$'\r'}"
  [ "$header" = "$expected_header" ] || { echo "상가(상권)정보 CSV 헤더가 아닙니다: $file" >&2; exit 1; }
done

docker inspect "$container" >/dev/null 2>&1 || {
  echo "DB 컨테이너 ${container}가 없습니다. docker ps로 이름을 확인하고 DB_CONTAINER로 넘겨 주세요." >&2
  exit 1
}

echo "DB 컨테이너: $container ($db_name)"
printf '  %s\n' "${files[@]}"

# prepare.sql → 파일마다 \copy(데이터는 바로 뒤에 이어 보내고 \. 로 끝냄) → apply.sql을 한 세션 · 한 트랜잭션으로 보냅니다.
{
  echo 'BEGIN;'
  # 임시 테이블을 지울 때의 "없어서 건너뜀" 안내는 감춥니다. 경고와 오류는 그대로 보입니다.
  echo 'SET client_min_messages TO warning;'
  cat "$here/prepare.sql"
  for file in "${files[@]}"; do
    echo '\copy store_rows FROM STDIN WITH (FORMAT csv, HEADER true)'
    cat "$file"
    [ -z "$(tail -c 1 "$file")" ] || echo
    echo '\.'
  done
  cat "$here/apply.sql"
  echo 'COMMIT;'
} | docker exec -i "$container" psql -X -q -v ON_ERROR_STOP=1 -U "$db_user" -d "$db_name"
