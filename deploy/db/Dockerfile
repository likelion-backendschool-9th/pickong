# check=skip=FromPlatformFlagConstDisallowed
# 운영 · 로컬 · 테스트가 같이 쓰는 DB 이미지: PostGIS 16-3.5 + pgvector (#542)
#   운영: deploy.yml의 db 잡이 빌드해 GHCR(pickong-db)에 올리고 compose.prod.yml이 받아 씁니다.
#   로컬: compose.override.yml이 이 파일로 빌드합니다.
#   테스트: PostgisImage(backend 테스트)가 이 파일로 빌드합니다.
# 이 파일을 바꾸면 compose.prod.yml의 db 이미지 태그도 함께 올립니다. 태그가 GHCR에 이미 있으면 배포가 새로 빌드하지 않습니다.
#
# 기본 이미지는 Debian 11(bullseye)이고, PostgreSQL 공식 apt 저장소는 bullseye 지원을 끝냈습니다.
# 그래서 보관 저장소(apt-archive)에서 pgvector만 받습니다. 운영 DB와 OS · PostgreSQL · PostGIS가 같아 데이터를 그대로 씁니다.
# 태그가 다시 올라와도 같은 이미지를 쓰도록 digest로 고정합니다(PostgreSQL 16.9, PostGIS 3.5.2).
# 이 기본 이미지는 amd64만 있어 플랫폼을 적어 둡니다. Apple Silicon 로컬 · 테스트는 에뮬레이션으로 돕니다(기존과 같음).
FROM --platform=linux/amd64 postgis/postgis:16-3.5@sha256:94146ac37bc61e2322f88016056c5920729cb8c64c8542ed590af8fc2abdac07

ARG PGVECTOR_VERSION=0.8.6-1.pgdg11+1

# Debian 저장소는 쓰지 않고 PostgreSQL 저장소 목록만 읽습니다. 지원이 끝난 bullseye 미러 상태에 빌드가 흔들리지 않게 합니다.
RUN sed -i 's#http://apt.postgresql.org/pub/repos/apt/#https://apt-archive.postgresql.org/pub/repos/apt/#' /etc/apt/sources.list.d/pgdg.list \
    && apt-get update -o Dir::Etc::sourcelist=- -o Dir::Etc::sourceparts=/etc/apt/sources.list.d \
    && apt-get install -y --no-install-recommends "postgresql-16-pgvector=${PGVECTOR_VERSION}" \
    && rm -rf /var/lib/apt/lists/*
