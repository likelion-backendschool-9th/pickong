# 찜콩 (Pickong)

> 당신의 마침표. 누군가의 "따옴표"가 됩니다
> 취향과 경험이 쌓이는 소셜 지도

## 폴더

```
pickong/
├── README.md                    저장소 안내 (이 문서)
├── AGENT.md                     공통 개발 규칙 (브랜치 · 커밋 · PR · 빌드)
├── common_blueprint.md          프론트·백엔드 공통 설계 (API 계약 · 용어 · 기능 정리)
├── frontend_blueprint.md        프론트엔드 설계 문서
├── backend_blueprint.md         백엔드 설계 문서 (헥사고날 구조)
├── .gitignore                   공통 무시 규칙 (OS · IDE · 로그 · 환경변수)
├── .editorconfig                공통 에디터 설정 (인코딩 · 줄바꿈 · 들여쓰기)
│
├── frontend/                    Next.js (App Router) · TypeScript · Tailwind
│   ├── src/
│   │   ├── app/                 라우트와 페이지 전용 코드
│   │   │   ├── (main)/(tabs)/   하단 내비게이션 화면: 홈 · 내 지도 · 컬렉션 · DM · 프로필(일정 탭 포함)
│   │   │   ├── (main)/(sub)/    세부 작업 화면: 게시물 작성 · 장소 · 링크 가져오기 · 검색 · DM 대화방 · 설정 등
│   │   │   └── globals.css      디자인 토큰 (@theme)
│   │   ├── widgets/             여러 기능을 조합한 화면 블록 (post-card)
│   │   ├── features/            사용자 동작 단위 (save-place · like-post · bookmark-post ...)
│   │   ├── entities/            도메인 모델 · API · 표시 UI (user · place · post · collection · plan)
│   │   └── shared/              도메인을 모르는 공통 코드 (ui · map · api · lib · config)
│   ├── mocks/                   개발용 mock API 서버 (handlers: 응답 규칙, fixtures: 샘플 데이터)
│   ├── public/                  정적 파일 (예시 사진)
│   └── README.md                프론트 실행 · mock 전환 · 폴더 설명
│
└── backend/                     Spring Boot 4.1 · Java 21 · Gradle
    ├── src/main/java/com/pickong/
    ├── src/main/resources/      application.yml
    ├── src/test/java/com/pickong/
    ├── build.gradle             의존성 · 빌드 설정
    ├── settings.gradle          프로젝트 이름
    ├── gradlew                  Gradle Wrapper (Gradle 설치 없이 실행, Windows는 gradlew.bat)
    ├── gradle/wrapper/          Wrapper가 내려받을 Gradle 버전 (9.8.2)
    └── README.md                백엔드 실행 · 프론트와 맞출 API 계약
```

공통 API 계약은 [common_blueprint.md](common_blueprint.md), 계층 규칙과 코드 배치 기준은 [frontend_blueprint.md](frontend_blueprint.md)와 [backend_blueprint.md](backend_blueprint.md)에 있습니다.

## 실행

| 대상 | 명령 | 주소 |
| --- | --- | --- |
| 프론트 + mock API | `cd frontend && npm ci && npm run dev` | http://localhost:3000 (mock: 4000) |
| 백엔드 | `cd backend && ./gradlew bootRun` | http://localhost:8080 |

기본 프론트 모드는 Mock입니다. 관리자 지도는 Mock 또는 구현된 백엔드 경로만 연결하는 모드로 실행할 수 있습니다. 회원 지도·상세와 기존 저장 API의 실제 연동은 격리 검증 옵션으로 켭니다. 기본 Mock은 관리자도 로그인한 뒤 사용합니다. [프론트 실행](frontend/README.md#mock-api--실제-백엔드), [백엔드 검증과 배포](backend/README.md#관리자-지도-검증과-배포-점검), [관리자 지도 API 계약](common_blueprint.md#511-관리자-지도-장소와-사진)을 참고합니다.

## 운영 배포

운영 주소는 https://pickong.newlecture.com 입니다. 여러 팀이 같이 쓰는 서버라 우리는 `127.0.0.1:3015` 하나만 엽니다. 서버의 호스트 프록시가 HTTPS를 끝내고 이 포트로 넘겨 줍니다.

```
호스트 프록시(443) → proxy(nginx, 3015) ─┬─ /api/v1/ws (채팅 WebSocket) → backend:8080
                                          └─ 나머지 (화면 · /api/*)      → frontend:3000 → (rewrites) backend:8080
backend → db(PostGIS + pgvector) · redis      ※ 바깥에 포트를 여는 건 proxy뿐
```

**자동 배포:** `dev → main` PR을 병합하면 GitHub Actions(`.github/workflows/deploy.yml`)가 배포합니다. 순서는 백엔드 테스트 → 이미지 빌드 → GHCR(`ghcr.io/likelion-backendschool-9th/pickong-{frontend,backend}:<커밋 SHA>`) → 서버에 SSH 접속 → `deploy/deploy.sh`(pull → up → healthy 확인 → nginx 다시 읽기)입니다. 서버에서는 빌드하지 않습니다. 되돌릴 때는 Actions에서 예전 Deploy 실행을 **Re-run** 합니다. 단, Flyway 마이그레이션은 되돌아가지 않으므로 스키마가 바뀐 릴리스는 이미지만 되돌리면 옛 코드와 DB가 맞지 않을 수 있습니다. 이때는 되돌리는 대신 고친 커밋으로 다시 배포합니다. 수동 배포는 Actions의 Deploy → Run workflow(main)로 합니다.

| 위치 | 값 |
| --- | --- |
| GitHub `production` Environment (main에서만 사용) · Secrets | `DEPLOY_SSH_KEY`(배포 전용 SSH 개인키), `DEPLOY_KNOWN_HOSTS`(서버 호스트 키), `DEPLOY_SSH_PORT`(서버 SSH 포트, 저장소에 적지 않음) |
| GitHub `production` Environment · Variables | 프론트 빌드 값: `NEXT_PUBLIC_NAVER_MAP_CLIENT_ID` · `NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT` · `MEDIA_PUBLIC_HOST`(필수), `NEXT_PUBLIC_NAVER_MAP_STYLE_ID` · `NEXT_PUBLIC_NAVER_MAP_GL` · `NEXT_PUBLIC_FIREBASE_*`(선택). 바꾸면 다음 배포부터 반영 |
| 서버 `~/app/pickong/.env` | `DB_PASSWORD` (`.env.prod.example`), `IMAGE_TAG`(배포가 적음) |
| 서버 `~/app/pickong/backend/.env` | JWT_SECRET · 소셜 로그인 · 저장소 · 외부 API 키 (`backend/.env.example`) |

**서버 준비 (처음 한 번):** 저장소를 `~/app/pickong`에 clone하고 `.env` · `backend/.env`를 만든 뒤(`chmod 600`), 배포 전용 SSH 공개키를 `~/.ssh/authorized_keys`에 넣습니다. 서버 저장소는 배포가 `git checkout`으로 맞추므로 손으로 고치거나 `git pull` 하지 않습니다.

**확인 · 로그 (서버):**

```bash
cd ~/app/pickong
docker compose -f compose.prod.yml ps                 # 전부 running, backend healthy
docker compose -f compose.prod.yml logs -f backend
curl -fsS http://127.0.0.1:3015/api/v1/actuator/health
```

**DB 이미지 갱신:** DB는 `deploy/db/Dockerfile`(PostGIS 16-3.5 + pgvector)로 만든 `ghcr.io/likelion-backendschool-9th/pickong-db` 이미지를 씁니다. 다른 이미지와 달리 태그가 커밋 SHA가 아니라 고정 버전(예: `16-3.5-pgvector0.8.6`)이라, 바뀌지 않으면 배포해도 DB 컨테이너가 다시 만들어지지 않습니다. 바꾸는 순서는 다음과 같습니다.

1. `deploy/db/Dockerfile`을 고치고, `compose.prod.yml`의 `db.image` 태그를 새 버전으로 올립니다. 태그를 그대로 두면 배포가 새로 빌드하지 않습니다.
2. 로컬(`docker compose up -d --build db`)과 PR 테스트(같은 Dockerfile로 빌드)로 확인합니다.
3. 릴리스 전에 서버에서 DB를 백업합니다. 배포 중 DB 컨테이너가 한 번 다시 만들어지고(짧은 중단) 백엔드도 다시 시작합니다.
4. `dev → main` 병합하면 Deploy의 `DB 이미지` 잡이 새 태그를 빌드해 올리고, 서버가 받아 다시 띄웁니다.
5. 반영 뒤 확인합니다.

```bash
cd ~/app/pickong
docker exec pickong-db-1 pg_dump -U pickong -d pickong -Fc > ~/pickong-$(date +%Y%m%d).dump   # 3. 백업
docker exec pickong-db-1 psql -U pickong -d pickong -c "SELECT name, default_version FROM pg_available_extensions WHERE name = 'vector'"   # 5. 확인
```

되돌릴 때는 `compose.prod.yml`의 태그를 예전 값으로 되돌려 배포합니다. 서버는 옛 DB 이미지를 지우지 않습니다.

`compose.prod.yml`은 이것 하나만 씁니다. `compose.yml`과 합치거나 `-f` 없이 `docker compose`를 부르면 로컬 개발 구성(mock · bootRun)이 뜹니다.

**장소 데이터 적재 (DB마다 처음 한 번):** 마이그레이션에는 장소가 없어서, 그대로 두면 장소 검색과 지도의 기본 장소(SYSTEM) 층이 비어 있습니다. 저장소 루트의 상가(상권)정보 CSV를 SYSTEM 장소로 넣습니다(#455, 약 5.6만 곳). 배포가 끝나 `place_external_refs` 마이그레이션이 적용된 뒤 실행합니다. 다시 실행해도 이미 넣은 상가는 건너뜁니다.

```bash
cd ~/app/pickong
bash backend/scripts/store-places/load.sh             # 저장소 루트의 *.csv 전부 → pickong-db-1
docker exec pickong-db-1 psql -U pickong -d pickong -c "select source_type, count(*) from places group by 1"
```

로컬 DB도 같은 명령입니다(백엔드를 한 번 띄워 마이그레이션을 적용한 뒤). 컨테이너 이름이 다르면 `DB_CONTAINER=...`로 넘깁니다. 규칙은 backend_blueprint의 place '상가 정보 적재'에 있습니다.

**외부 콘솔에 운영 도메인 등록:** 카카오 · Google 로그인 Redirect URI(`https://pickong.newlecture.com/api/v1/auth/oauth2/callback/kakao`, `.../google`), 네이버 지도 Web 서비스 URL. 웹 푸시는 Firebase Cloud Messaging만 쓰고 Firebase 로그인은 쓰지 않아 승인 도메인 등록이 필요 없습니다.

`FRONTEND_BASE_URL` · `COOKIE_SECURE` · DB · Redis 주소는 `compose.prod.yml`이 넣으므로 `backend/.env`의 값은 쓰이지 않습니다.

**로컬에서 운영 구성 시험:** 운영 DB 볼륨과 섞이지 않게 프로젝트 이름을 따로 줍니다.

```bash
docker build --target runner -t ghcr.io/likelion-backendschool-9th/pickong-backend:local backend
docker build --target runner --build-arg NEXT_PUBLIC_NAVER_MAP_CLIENT_ID=... -t ghcr.io/likelion-backendschool-9th/pickong-frontend:local frontend
IMAGE_TAG=local DB_PASSWORD=test docker compose -p pickong-prodtest -f compose.prod.yml up -d --wait
docker compose -p pickong-prodtest -f compose.prod.yml down -v
```

## 필요한 도구

- Node.js 24 이상 (mock 서버가 TypeScript를 바로 실행합니다)
- JDK 21
