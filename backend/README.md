# 찜콩 백엔드

Spring Boot 4.1 · Java 21 · Gradle · PostgreSQL 16(PostGIS) · Flyway.

## 실행

```bash
docker compose up -d db   # 저장소 루트에서. 로컬 PostgreSQL(PostGIS) 실행 (compose.override.yml의 db 서비스)
./gradlew bootRun         # http://localhost:8080 — 시작할 때 Flyway 마이그레이션이 자동 적용됩니다
./gradlew test            # Docker Desktop이 켜져 있어야 합니다 (아래 '테스트')
./gradlew build           # 컴파일 + 테스트 + jar 생성 (build/libs/)
```

### Docker로 프론트 · 백엔드 · DB 실행 (mock 없이)

프론트의 모든 API 요청이 mock 대신 실제 백엔드로 갑니다. Docker Desktop만 있으면 되고, 명령은 모두 **저장소 루트**에서 실행합니다.

**1. `backend/.env` 준비 (처음 한 번)**

아래 '처음 실행할 때: `backend/.env`'를 따라 만듭니다. `JWT_SECRET`이 없으면 백엔드가 시작하지 않습니다.

**2. 이미 켜 둔 것 끄기**

```bash
docker compose down
```

DB 데이터는 남습니다. 터미널에서 `npm run dev`나 `./gradlew bootRun`을 실행 중이면 그것도 끕니다. (3000 · 8080 포트가 겹칩니다)

**3. 실행**

```bash
docker compose -f compose.yml -f compose.override.yml -f compose.backend.yml up -d --build
```

- `compose.backend.yml`이 mock을 빼고 프론트를 백엔드에 연결합니다. 이 파일 없이 `docker compose up`을 실행하면 프론트는 mock에 연결됩니다.
- 백엔드가 `healthy`가 된 뒤 프론트가 켜집니다. 처음에는 Gradle과 의존성을 내려받아 몇 분 걸립니다. 시작할 때 Flyway 마이그레이션이 자동으로 적용됩니다.
- `frontend/.env.local`의 `API_BASE_URL`을 바꿔도 Docker로 켠 프론트에는 적용되지 않습니다.

**4. 확인**

| 주소 | 정상일 때 |
| --- | --- |
| http://localhost:3000 | 화면이 열림 |
| http://localhost:3000/api/v1/actuator/health | `"status":"UP"` (프론트를 거쳐 백엔드가 응답) |
| http://localhost:8080/api/v1/swagger-ui.html | API 문서 |

**자주 쓰는 명령**

| 할 일 | 명령 |
| --- | --- |
| 백엔드 로그 | `docker compose logs -f backend` |
| 프론트 로그 | `docker compose logs -f frontend` |
| 모두 끄기 | `docker compose down` |
| mock으로 돌아가기 | `docker compose down` 뒤 `docker compose up -d` |

`docker compose down -v`는 DB 데이터까지 지웁니다.

**수정한 내용 반영**

| 수정한 것 | 명령 |
| --- | --- |
| 프론트 코드 | 자동 반영 |
| 백엔드 코드, `build.gradle` | `docker compose restart backend` |
| `backend/.env`, compose 파일의 백엔드 설정 | `docker compose up -d backend` (`restart`는 바뀐 값을 읽지 않습니다) |
| `backend/Dockerfile` | `docker compose up -d --build backend` |
| 실행용(`runner`) 이미지 | 아래 '실행용 이미지 확인'을 다시 실행 |

**실행용 이미지 확인**

위 방법은 개발용(`development`)이라 소스를 마운트해 `bootRun`으로 실행합니다. 배포에 쓰는 실행용(`runner`)은 jar만 담고 있어, 코드를 바꾸면 이미지를 다시 빌드해야 합니다. DB를 켠 상태에서 8081 포트로 확인합니다.

```bash
docker compose up -d db
docker compose -f compose.yml build backend
docker run --rm --network pickong_default -p 127.0.0.1:8081:8080 \
  --env-file backend/.env -e DB_URL=jdbc:postgresql://db:5432/pickong pickong-backend
```

http://localhost:8081/api/v1/actuator/health 가 `"status":"UP"`이면 정상입니다. `.env`는 이미지에 들어가지 않으므로 환경변수로 넣습니다. 네트워크와 이미지 이름은 저장소 폴더 이름이 `pickong`일 때 기준입니다.

이미지 빌드는 테스트를 실행하지 않습니다. 테스트는 PR 전에 `./gradlew build`로 확인합니다.

**참고**

- 로그인하지 않으면 대부분의 API가 401을 응답합니다. 로그인하려면 `backend/.env`에 카카오나 Google 키가 있어야 합니다.
- 아직 백엔드에 없는 API를 쓰는 화면은 동작하지 않습니다. 이런 화면은 mock으로 확인합니다.
- 백엔드가 `unhealthy`이거나 종료되면 `docker compose logs backend`에서 원인을 확인합니다.
- `Detected resolved migration not applied to database: 9` 오류로 백엔드가 시작하지 않으면 이슈 #113을 확인합니다.

### DB 접속 정보

`application.yml`은 환경변수를 읽고, 없으면 로컬 db 서비스 값을 씁니다. 운영에서는 반드시 환경변수로 넣습니다.

| 환경변수 | 로컬 기본값 |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/pickong` |
| `DB_USERNAME` | `pickong` |
| `DB_PASSWORD` | `pickong` |
| `JWT_SECRET` | **없음 (필수).** 없거나 32바이트보다 짧으면 앱이 시작하지 않습니다 |
| `COOKIE_SECURE` | `true`. 로컬(http://localhost)은 `.env`에서 `false` |
| `COOKIE_DOMAIN` | 비움 (지금 도메인에만 쿠키 저장) |
| `FRONTEND_BASE_URL` | `http://localhost:3000`. 소셜 로그인 콜백 주소 · 로그인 후 이동할 화면의 기준 |
| `KAKAO_CLIENT_ID` · `KAKAO_CLIENT_SECRET` | 없으면 앱은 뜨지만 카카오 로그인만 실패. **값이 빈 줄(`KAKAO_CLIENT_ID=`)은 "없음"이 아니라 빈 값이라 앱이 시작하지 않으니** 키가 없으면 줄을 주석으로 둡니다 |
| `GOOGLE_CLIENT_ID` · `GOOGLE_CLIENT_SECRET` | 위와 같음 (없으면 Google 로그인만 실패, 빈 줄은 시작 실패) |
| `STORAGE_ENDPOINT` · `STORAGE_REGION` · `STORAGE_ACCESS_KEY_ID` · `STORAGE_SECRET_ACCESS_KEY` | 사진 저장소(Supabase Storage S3 호환 API). 없거나 빈 값이면 앱은 뜨고 사진 업로드만 503 (`.env.example` 설명 참고) |
| `STORAGE_PUBLIC_BUCKET` · `STORAGE_FEED_BUCKET` · `STORAGE_DM_BUCKET` | `public-images` · `feed-images` · `dm-images` |
| `STORAGE_PUBLIC_BASE_URL` | 공개 버킷 주소 `https://프로젝트ID.supabase.co/storage/v1/object/public/public-images` (관리자 장소 사진) |

### 처음 실행할 때: `backend/.env`

비밀값은 git에 올라가지 않는 `backend/.env`에 넣으면 Spring이 직접 읽습니다. (운영은 환경변수로 넣습니다)

```bash
cp .env.example .env
echo "JWT_SECRET=$(openssl rand -base64 32)" >> .env   # 또는 .env를 열어 직접 채움
```

### 스키마 (Flyway)

- 스키마는 `src/main/resources/db/migration`의 Flyway 파일로만 만듭니다. JPA 스키마 자동 생성 · 검증(`ddl-auto`)은 쓰지 않습니다.
- `V1__init_schema.sql`(전체 스키마)와 `V2__init_seed_data.sql`(장소 카테고리 · 약관)이 처음 스키마입니다. 2026-12-03에 V1~V58을 합쳤습니다.
- 이미 적용된 마이그레이션 파일은 고치지 않습니다. 바꿀 것이 있으면 새 파일 **`V{yyyyMMddHHmm}__{설명}.sql`**(만든 시각, 예: `V202612041530__add_place_name_search.sql`)을 추가합니다. 자세한 규칙은 `backend_blueprint.md` 0.1 '마이그레이션'.
- 합치기 전에 만든 로컬 DB는 체크섬이 달라 앱이 뜨지 않습니다. DB 볼륨만 지우고 다시 띄우세요: `docker compose rm -sf db && docker volume rm pickong_db_data && docker compose up -d db` (프로젝트 폴더 이름이 `pickong`일 때. 볼륨 이름은 `docker volume ls`로 확인)

### 테스트

- DB가 필요 없는 테스트(서비스 · 컨트롤러 단위 테스트)는 Mockito로 DB 없이 돕니다.
- DB가 필요한 테스트는 `@Import(TestcontainersConfiguration.class)`를 붙이면 실제 PostgreSQL(PostGIS 16) 컨테이너에서 Flyway를 적용한 뒤 실행됩니다.
- **Docker Desktop이 꺼져 있으면 DB 테스트는 실패합니다.** (건너뛰지 않음 — CI가 없어서, 건너뛰면 아무도 DB 테스트를 돌리지 않게 되기 때문)

Gradle을 따로 설치하지 않아도 `./gradlew`가 필요한 버전(9.8.2)을 내려받습니다. Windows에서는 `gradlew.bat`을 씁니다. JDK 21이 필요합니다.

의존성은 `build.gradle`의 `dependencies`에 추가합니다. 버전은 Spring Boot가 관리하므로 Boot가 관리하지 않는 라이브러리만 버전을 적습니다.

| 주소 | 내용 |
| --- | --- |
| `GET /api/v1/actuator/health` | 상태 확인 (servlet path가 `/api/v1`이라 actuator도 그 아래에 있습니다) |
| `/api/v1/swagger-ui.html` | API 문서. POST · PATCH · DELETE를 보낼 때 CSRF 헤더를 자동으로 붙입니다 |
| `/api/v1/v3/api-docs` | OpenAPI 스펙 JSON. 프론트는 이 스펙으로 DTO 타입을 생성할 수 있습니다 |
| `ws://localhost:8080/api/v1/ws` | 채팅 STOMP 엔드포인트 (아래 '채팅 실시간') |

### 채팅 실시간 (WebSocket · STOMP · Redis)

- 연결: `ws://localhost:8080/api/v1/ws` (STOMP, SockJS 없음). 서블릿 경로가 `/api/v1`이라 엔드포인트도 그 아래에 있고, REST와 같은 로그인 쿠키 · 약관 · 계정 상태 확인을 거칩니다. Origin은 `FRONTEND_BASE_URL`만 받습니다.
- 보내기 `/app/dm.send` · `/app/dm.read`, 받기 `/user/queue/dm` · `/user/queue/errors`. 메시지 형식은 `common_blueprint.md` 5.9, 서버 구조는 `backend_blueprint.md` 5.4입니다.
- **Redis는 선택입니다.** `REDIS_HOST`가 없으면 Redis 없이 서버 안에서만 전달합니다(로컬 · 서버 1대). `bootRun`과 테스트에 Redis가 필요 없습니다.
- 서버 간 중계를 써 보려면 저장소 루트에서 `docker compose --profile redis up -d redis`를 실행하고 `backend/.env`에 `REDIS_HOST=localhost`(Docker로 띄운 백엔드는 `redis`)를 넣습니다. 서버가 여러 대인 운영에서는 반드시 켭니다.
- 테스트에서는 Redis 중계 테스트(`RedisUserPushRelayIntegrationTest`)만 Redis 컨테이너를 따로 띄웁니다.

### 게시물 의미검색 (임베딩 서버)

- **임베딩 서버는 선택입니다.** `EMBEDDING_BASE_URL`이 없으면 의미검색을 끄고 키워드 검색만 씁니다. `bootRun`과 테스트에 임베딩 서버가 필요 없습니다.
- 써 보려면 저장소 루트에서 `docker compose --profile embedding up -d embedding`을 실행하고 `backend/.env`에 `EMBEDDING_BASE_URL=http://localhost:8081`(Docker로 띄운 백엔드는 `http://embedding:80`)을 넣습니다. 처음에는 이미지와 모델을 받아 1~2분 걸립니다.
- **Apple Silicon(M 시리즈) Mac:** 기본 이미지는 amd64 전용이라 `no matching manifest`로 뜨지 않습니다. 저장소 루트 `.env`에 `EMBEDDING_IMAGE_TAG=cpu-arm64-1.10.1`을 넣고 실행합니다.
- 동작 확인:

  ```bash
  curl -s -X POST localhost:8081/embed -H 'Content-Type: application/json' -d '{"inputs":"query: 조용한 데이트"}'   # 384개 숫자 배열
  ```

### 관리자 지도 검증과 배포 점검

관리자 목록은 지도 핀을 보존하기 위해 활성 PUBLIC 배열 계약을 유지합니다. 데이터가 커지면 목록용 서버 검색·커서와 지도용 bbox 조회를 분리합니다. USER 장소는 읽기 전용입니다.

[관리자 장소·사진 API 계약](../common_blueprint.md#511-관리자-지도-장소와-사진)과 [백엔드 ERD](../backend_blueprint.md#place)를 참고합니다. Java 21과 Docker Desktop이 필요합니다. 로컬 개발은 프로젝트 Compose의 PostGIS를 사용합니다. Compose 실행 전 대상 DB가 로컬 개발용인지 확인한 뒤 백엔드를 시작하면 Flyway가 적용됩니다. 배포 전에는 대상 환경의 적용 이력과 원격 버전을 대조합니다.

DB 통합 검증은 개발 DB와 별도로 `@ServiceConnection`이 제공하는 PostgreSQL 16/PostGIS Testcontainers를 사용합니다. 실제 환경 파일이 없는 작업 디렉터리에서 DB·저장소(STORAGE_*) 환경변수를 전달하지 않고 실행합니다. 전체는 Gradle Wrapper의 `build`, 스키마 중심은 `test --tests '*PlaceHoursSchemaMigrationTest' --tests '*AdminMediaOwnershipMigrationTest'`입니다. 실제 관리자 로그인·인가·회원 상세 HTTP는 `test --tests '*AdminSessionHttpIntegrationTest'`로 검증합니다. 격리 Testcontainers는 테스트가 종료되면 정리됩니다. 사용자 개발 Compose는 평소 실행한 서비스만 `docker compose stop`으로 멈춥니다.

관리자 API의 상태 변경은 활성 세션과 CSRF가 필요합니다. 세션은 인스턴스 메모리, 15분 유휴 만료, `pickong_admin_sid`, Path `/api/v1/admin`, HttpOnly, SameSite=Lax를 사용합니다. 로그인·로그아웃 Secure는 같은 설정을 읽습니다. 로그인 시도는 1분당 계정 10회, 서버가 관측한 연결 주소 120회입니다. 전달 헤더에서 주소를 임의로 뽑지 않습니다. 제한은 인스턴스별이고 계정 제한은 악의적으로 소진될 수도 있어, 운영에서는 신뢰 프록시·엣지 제한과 다중 인스턴스 정책을 별도로 정합니다.

사진 저장소(Supabase Storage)는 위 `STORAGE_*` 환경변수를 사용합니다. 관리용 객체 키는 서버가 공개 버킷의 `admin-places/` 아래 생성합니다. Supabase는 CORS를 모든 출처에 열어 두어 따로 구성하지 않습니다(2026-12-01 확인). Supabase는 PUT의 `If-None-Match: *`를 무시하므로 업로드 주소 유효 시간(5분) 안에는 같은 크기 · 종류로 덮어쓸 수 있습니다. AWS S3로 옮기면 412로 다시 막힙니다. PUT의 파일 크기는 서명에 포함되고 Confirm은 HEAD와 ETag 조건부 범위 GET으로 컨테이너 시그니처를 검사합니다. 전체 이미지 디코딩은 현재 범위 밖입니다. 가짜 저장소와 오프라인 서명으로 재현할 수 있는 검증과 실제 PUT·HEAD·GET·공개 URL·CORS를 별도로 기록합니다.

배포 전 읽기 전용 집계 SQL은 위 절을 사용합니다. 이미 적용된 Flyway의 이름과 체크섬을 보존합니다. 사진 교체·제거와 장소 삭제는 저장소의 기존 파일을 유지합니다. 미참조 객체의 수명과 정리 작업의 담당자는 운영 배포 전에 합의합니다.

대상 환경 담당자는 승인된 읽기 전용 접속에서 아래 이력을 확인합니다. dev V28 이후 영업시간 V29, 관리자 미디어 V30, 일반 부분 인덱스 V31 순서입니다. 예전 PR의 관리자 V22·V23이 기록된 환경은 배포를 보류하고, 백업 복제본에 정식 이력을 재현한 뒤 데이터·참조 보존을 검증하는 별도 DBA 전환 계획을 승인받습니다.

```sql
SELECT installed_rank, version, script, checksum, success
FROM flyway_schema_history
WHERE version IN ('22', '23', '28', '29', '30', '31')
ORDER BY installed_rank;
```

## 인증 · 보안

- **인증:** 쿠키 `pickong_at`의 Access Token(JWT, HS256, 15분)을 매 요청 검증합니다. 세션은 쓰지 않습니다.
- **로그인 유지:** 쿠키 `pickong_rt`의 Refresh Token(랜덤 문자열, 7일, DB에는 SHA-256 해시만)으로 재발급합니다.
  - `POST /api/v1/auth/refresh`: 204 + 새 쿠키 두 개. 쓴 Refresh Token은 폐기되고 만료는 다시 7일로 연장됩니다.
  - 이미 폐기된 토큰이 다시 오면(탈취 의심) 그 로그인 세션 전체를 폐기하고 401 `REFRESH_TOKEN_REUSED`. 정지 · 탈퇴 회원은 401 `ACCOUNT_UNAVAILABLE`. 실패하면 쿠키도 지웁니다.
  - `POST /api/v1/auth/logout`: 이 기기의 세션만 폐기하고 쿠키 삭제, 항상 204.
  - 쿠키: 모두 HttpOnly · SameSite=Lax · Secure(`COOKIE_SECURE`). Access는 `Path=/`, Refresh는 `Path=/api/v1/auth`.
  - 정리: 만료된 지 7일이 지난 토큰 행은 매일 04:00(한국 시간) `ExpiredTokenCleanupScheduler`가 지웁니다. 기간 · 시각은 `pickong.auth.refresh-token.cleanup-retention` · `cleanup-cron`.
- **기본은 로그인 필요**이고, 공개 경로는 `auth/adapter/in/security/SecurityConfig`의 `PUBLIC_PATHS`에만 둡니다.
  - 경로는 `/api/v1`을 빼고 적습니다. DispatcherServlet이 `/api/v1`에 매핑되어 있으면 Spring Boot가 보안 경로의 기준을 `/api/v1`로 잡기 때문입니다 (`"/auth/**"` = `/api/v1/auth/**`).
  - `/feeds/**`는 #38(피드 인증 연동) 전까지 임시로 공개입니다.
- **컨트롤러에서 로그인 회원 받기:**
  ```java
  @PostMapping("/feeds")
  FeedResponse create(@CurrentUser LoginUser user, ...)                       // 비로그인이면 401
  @GetMapping("/feeds/{feedId}")
  FeedResponse get(@CurrentUser(required = false) LoginUser viewer, ...)      // 비로그인이면 null
  ```
- **권한 없음:** `throw new BusinessException(CommonErrorCode.FORBIDDEN)` → 403
- **CSRF:** 상태를 바꾸는 요청(POST · PUT · PATCH · DELETE)은 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보내야 합니다. 없으면 403 `INVALID_CSRF_TOKEN`. Swagger UI는 자동으로 붙이고, Postman은 GET 응답의 `XSRF-TOKEN` 쿠키 값을 헤더에 넣습니다.
- **오류 응답:** `{ "status", "code", "message" }`. 오류 코드는 모듈마다 `ErrorCode`를 구현한 enum으로 둡니다 (`feed/domain/FeedErrorCode`, 공통은 `common/error/CommonErrorCode`).

## 소셜 로그인 (카카오 · Google)

- 시작: `GET /api/v1/auth/oauth2/authorization/{kakao|google}` (프론트의 버튼이 이 주소로 페이지 이동)
- 콜백: `/api/v1/auth/oauth2/callback/{kakao|google}` (제공자가 돌려보냄, 프론트 도메인으로 받아 Next가 백엔드로 전달)
- 결과:
  - 기존 회원 → Access · Refresh 쿠키 발급 → `{FRONTEND_BASE_URL}/feed`
  - 신규 회원 → 임시 가입 쿠키 `pickong_signup`(30분) → `{FRONTEND_BASE_URL}/signup`
  - 정지 · 탈퇴 → `/login?error=ACCOUNT_UNAVAILABLE`, 이메일이 다른 계정에 있음 → `/login?error=EMAIL_ALREADY_REGISTERED&provider=kakao|google`
  - 취소 → `/login?error=OAUTH_CANCELLED`, state 불일치 · 제공자 오류 → `/login?error=OAUTH_FAILED`
- OAuth state는 서버 세션 대신 서명된 쿠키 `pickong_oauth`(10분)에 보관하고, 콜백의 state와 비교합니다(로그인 CSRF 방어).
- **OAuth2 경로(시작 · 콜백)는 보안 설정에서 `/api/v1`을 포함한 전체 경로로 적습니다.** 인가 규칙(`PUBLIC_PATHS`)과 달리 OAuth2 필터에는 Spring Boot의 basePath가 붙지 않습니다.

### 최초 가입 온보딩 (임시 가입 쿠키 `pickong_signup`로 동작)

| API | 결과 |
| --- | --- |
| `GET /api/v1/auth/signup` | 200 소셜 계정 정보 `{provider, name, profileImageUrl, email}` · 401 `SIGNUP_SESSION_EXPIRED` · 409 `ALREADY_REGISTERED`(이미 로그인) |
| `GET /api/v1/auth/username-availability?username=` | 200 `{available}` (대소문자 무시, 예약어는 false) · 400 `INVALID_USERNAME` |
| `POST /api/v1/auth/signup` `{username, name, useSocialProfileImage, agreedTerms}` | 200 `{username}` + 세션 쿠키, 가입 쿠키 삭제 · 400 `INVALID_USERNAME` · `INVALID_NAME` · `REQUIRED_TERMS_NOT_AGREED` · `UNKNOWN_TERMS` · 409 `USERNAME_TAKEN` · `EMAIL_ALREADY_REGISTERED` · `SOCIAL_ACCOUNT_ALREADY_LINKED` · `ALREADY_REGISTERED` · 401 `SIGNUP_SESSION_EXPIRED` |
| `DELETE /api/v1/auth/signup` | 204, 가입 쿠키 삭제 |

- 회원 생성 · 소셜 계정 연결 · 약관 동의가 한 트랜잭션이라, 하나라도 실패하면 아무것도 남지 않습니다.
- 약관 데이터는 Flyway `V2__init_seed_data.sql`에 있습니다. 약관을 바꿀 때는 새 버전 행을 넣는 새 마이그레이션을 추가합니다.

### 로그인 수단 관리 (로그인 필요, `{provider}`는 `kakao` · `google`)

| API | 결과 |
| --- | --- |
| `GET /api/v1/me/social-accounts` | 200 `[{provider, email, connectedAt, canUnlink}]` 연결 순서대로. 가입할 때 쓴 수단만 `canUnlink=false` |
| `POST /api/v1/me/social-accounts/{provider}` | 200 `{authorizationUrl}` (연결 토큰 5분) · 409 `PROVIDER_ALREADY_LINKED` · 400 `INVALID_INPUT` |
| `DELETE /api/v1/me/social-accounts/{provider}` | 204 · 404 `SOCIAL_ACCOUNT_NOT_LINKED` · 409 `SIGNUP_METHOD_CANNOT_BE_UNLINKED` |

- 연결 흐름: `POST`로 받은 `authorizationUrl`(`/api/v1/auth/oauth2/authorization/{provider}?link=…`)로 이동 → 제공자 계정 선택 · 동의 → 같은 콜백 → `{FRONTEND_BASE_URL}/settings/login-methods?linked=kakao`
- 연결 실패는 `/settings/login-methods?error=…`: `LINK_EXPIRED`(연결 토큰 만료 · 위조, 로그인 쿠키 없음 · 다른 회원) · `SOCIAL_ACCOUNT_ALREADY_LINKED` · `PROVIDER_ALREADY_LINKED` · `EMAIL_ALREADY_REGISTERED` · `ACCOUNT_UNAVAILABLE` · `OAUTH_CANCELLED` · `OAUTH_FAILED`
- 해제는 찜콩에서만 합니다. 카카오 · Google 쪽 앱 연결은 사용자가 각 계정 설정에서 끊을 수 있습니다.

### 내 정보 · 프로필 수정 (로그인 필요)

| API | 결과 |
| --- | --- |
| `GET /api/v1/me` | 200 `{id, username, nickname, name, profileImageUrl, bio, region, postCount, followerCount, followingCount, isFollowing, isMe, isCreator, usernameChangeableAt}` |
| `PATCH /api/v1/me` `{username?, name?, bio?, region?}` | 200 바뀐 내 정보 · 400 `INVALID_USERNAME` · `INVALID_NAME` · `INVALID_BIO` · `INVALID_REGION` · 409 `USERNAME_TAKEN` · `USERNAME_CHANGE_TOO_SOON` |

- 보낸 항목만 바꾸고, `null`을 보내면 지웁니다(아이디 제외). 한 항목이라도 틀리면 아무것도 저장하지 않습니다.
- 아이디는 14일에 한 번만 바꿀 수 있습니다(가입 후 첫 변경은 바로). 다음 변경 가능 시각은 `usernameChangeableAt`(지금 가능하면 null).
- `id`는 `users.public_id`, `nickname`은 이름 ?? 아이디입니다.

### 약관 (전문은 로그인 없이, 동의 관리는 로그인 필요)

| API | 결과 |
| --- | --- |
| `GET /api/v1/terms/{type}` (`service` · `privacy` · `marketing`, 대소문자 무관) | 200 `{type, title, required, version, effectiveDate, sections: [{heading, body}]}` 지금 시행 중인 버전 · 404 `TERMS_NOT_FOUND` |
| `GET /api/v1/me/agreements` | 200 `[{type, title, required, version, agreed, agreedAt}]` SERVICE · PRIVACY · MARKETING 순서. 동의했으면 동의한 버전과 그 버전의 제목 |
| `PATCH /api/v1/me/agreements` `{type, agreed}` | 200 바뀐 목록 · 400 `REQUIRED_TERMS_CANNOT_BE_REVOKED`(필수 약관) · `UNKNOWN_TERMS` · `INVALID_INPUT`(agreed가 없거나 true · false가 아님) |
| `GET /api/v1/me/agreements/pending` | 200 `[{type, title, required, version}]` 지금 동의 받을 약관(재동의). 없으면 `[]` |
| `POST /api/v1/me/agreements` `{agreedTerms}` | 200 바뀐 동의 목록 · 400 `REQUIRED_TERMS_NOT_AGREED`(동의 받을 필수 약관이 빠짐) · `UNKNOWN_TERMS` |
| (재동의 전 그 밖의 로그인 API) | 403 `TERMS_RECONSENT_REQUIRED`. `/terms/**` · `/me/agreements/**` · `GET /me` · `POST /me/withdrawal`(탈퇴 신청) · `/auth/**`는 열림 |

- 지금 시행 중인 약관: 서비스 이용약관 · 개인정보 **1.1**(V12, 2026-11-25 시행, 재동의 필요 없음 — 탈퇴 · 재가입 · 파기 조항 추가), 마케팅 1.0. 1.0에 동의한 회원의 동의는 그대로 유효합니다.
- 약관 본문은 `terms_sections`에 버전마다 저장합니다. 문구를 바꿀 때는 `terms`에 새 버전 행과 조항을 넣는 새 마이그레이션을 추가하고, 기존 행은 고치지 않습니다(회원이 동의한 버전의 내용을 남기기 위해). 버전 행과 조항은 꼭 같은 마이그레이션에 넣습니다.
- 새 버전마다 `requires_reconsent`(V10)를 정합니다. `true`면 이전 버전에 한 동의를 인정하지 않아, 필수 약관은 동의할 때까지 서비스를 쓸 수 없고 선택 약관은 예전에 동의했던 회원에게 다시 묻습니다. 문구 정리처럼 다시 물을 필요가 없으면 `false`(기본값). 새 필수 약관 종류를 추가할 때는 `true`로 넣어야 기존 회원에게 묻습니다.
- 철회는 `user_terms_agreements.revoked_at`만 채우고 기록을 지우지 않습니다. 이미 같은 상태면 아무것도 바꾸지 않습니다.
- 철회하지 않은 동의는 부분 유니크 인덱스(V8)로 버전마다 하나만 남아, 동의 요청이 동시에 와도 중복되지 않습니다.

### 회원 탈퇴 (30일 유예 후 익명화)

| API | 결과 |
| --- | --- |
| `POST /api/v1/me/withdrawal` `{reason, detail}` | 204, 모든 기기 세션 폐기 · 쿠키 삭제 · 400 `INVALID_WITHDRAWAL_REASON` · 409 `WITHDRAWAL_NOT_ALLOWED` |
| `GET /api/v1/auth/withdrawal` (탈퇴 취소 쿠키) | 200 `{username, requestedAt, anonymizeAt}` · 401 `RESTORE_SESSION_EXPIRED` · 409 `WITHDRAWAL_NOT_CANCELLABLE` |
| `POST /api/v1/auth/withdrawal/cancel` (탈퇴 취소 쿠키) | 200 `{username}` + 세션 쿠키, 탈퇴 취소 쿠키 삭제 · 오류는 위와 같음 |
| `DELETE /api/v1/auth/withdrawal` | 204, 탈퇴 취소 쿠키만 삭제 (탈퇴는 그대로) |

- 탈퇴 중인 회원이 소셜 로그인하면 로그인 세션 대신 탈퇴 취소 쿠키(`pickong_restore`, 10분)를 받고 `/account/restore`로 갑니다. 30일이 지났으면 `/login?error=ACCOUNT_UNAVAILABLE`.
- 매일 04:30(한국 시간)에 신청 후 30일이 지난 회원을 익명화합니다(`pickong.user.withdrawal.anonymize-cron`). 개인정보를 지우고 아이디를 `deleted_{id}`로 바꾸며, 소셜 연결 · 토큰도 같은 트랜잭션에서 지웁니다. 실패한 회원은 다음 날 다시 처리됩니다.
- 탈퇴 사유는 `withdrawal_reasons`(V11)에 회원 id 없이 날짜만 붙여 저장합니다.

### 개발자 콘솔에서 직접 설정할 것

**카카오** (developers.kakao.com > 내 애플리케이션)
1. 앱 키 > REST API 키 → `KAKAO_CLIENT_ID`
2. 보안 > Client Secret 코드 생성 · 활성화 → `KAKAO_CLIENT_SECRET`
3. 카카오 로그인 > 활성화, Redirect URI 등록: `http://localhost:3000/api/v1/auth/oauth2/callback/kakao` (운영: `https://프론트도메인/api/v1/auth/oauth2/callback/kakao`)
4. 앱 설정 > 비즈 앱 전환 (개인 개발자도 가능). 비즈 앱이 아니면 이메일 동의항목을 켤 수 없습니다.
5. 카카오 로그인 > 동의항목: 닉네임 · 프로필 사진(필수 또는 선택), 카카오계정(이메일) **필수 동의**
   - 백엔드가 이 세 항목(`profile_nickname`, `profile_image`, `account_email`)을 요청하므로 하나라도 "사용 안 함"이면 카카오 로그인 뒤 `KOE205` 오류가 납니다.
6. 플랫폼 > Web 사이트 도메인: `http://localhost:3000` (운영 도메인 추가)

**Google** (console.cloud.google.com > API 및 서비스)
1. OAuth 동의 화면 설정 (범위: `openid`, `email`, `profile`), 테스트 단계에서는 테스트 사용자 추가
2. 사용자 인증 정보 > OAuth 2.0 클라이언트 ID(웹 애플리케이션) 생성 → `GOOGLE_CLIENT_ID` · `GOOGLE_CLIENT_SECRET`
3. 승인된 리디렉션 URI: `http://localhost:3000/api/v1/auth/oauth2/callback/google` (운영 주소 추가)

**로컬에서 실제 로그인 확인**: 키를 넣은 뒤 `frontend/.env.local`에 `BACKEND_URL=http://localhost:8080`을 넣고 백엔드와 프론트(`npm run dev`)를 띄워 `http://localhost:3000/login`에서 시작합니다. (Redirect URI가 3000이라 8080으로 직접 열면 콜백이 프론트로 돌아옵니다)

## 관리자 GA4 재방문 참여 시간

기존 Google 태그가 데이터를 수집하는 GA4 웹 속성을 사용합니다. 이 기능은 수집 설정을 변경하지 않고 보고서만 조회합니다.

1. Google Cloud에서 Analytics Data API를 활성화하고, 전용 서비스 계정에 GA4 속성의 뷰어 권한을 부여합니다.
2. 백엔드의 비공개 `.env`에 숫자로 된 `GA4_PROPERTY_ID`와 서비스 계정 JSON을 한 줄로 Base64 인코딩한 `GA4_CREDENTIALS_BASE64`를 설정합니다. Base64는 암호화가 아니므로 키와 동일하게 관리합니다.
3. GA4 속성의 보고 시간대를 서울로 맞춥니다. 서버는 `FRONTEND_BASE_URL`의 호스트에서 수집된 기록만 조회합니다.

키가 없으면 관리자 화면에 미연결 상태가 표시됩니다. 자세한 권한 부여는 [GA4 Data API 공식 안내](https://developers.google.com/analytics/devguides/reporting/data/v1/quickstart)를 참고합니다.

## 프론트엔드와 맞출 것

- **API 계약**: 프론트는 지금 `frontend/mocks/`의 mock 서버로 동작합니다. 엔드포인트와 응답 형태는 `frontend/mocks/handlers/`, 샘플 데이터는 `frontend/mocks/fixtures/`가 기준입니다.
- **경로**: 모든 API는 `/api/`로 시작합니다. 프론트는 같은 도메인의 `/api/*`로 요청하고 Next가 백엔드로 전달하므로 CORS 설정은 필요 없습니다.
- **오류 응답**: `{ "status": 404, "code": "FEED_NOT_FOUND", "message": "사용자에게 보여줄 문장" }` 형태로 보냅니다. 프론트는 HTTP 상태와 `code`로 분기하고 `message`를 그대로 표시합니다.
- **권한**: 비공개·팔로워 공개 리소스의 접근 판단은 백엔드가 합니다. 볼 수 없으면 403 또는 404를 보냅니다.

프론트를 이 서버에 연결하려면 `frontend/.env.local`에 `API_BASE_URL=http://localhost:8080`을 넣고 `npm run next`로 Next만 실행합니다.

## 추가할 것

- 로그인 · 세션 (카카오 · Google 소셜 로그인, JWT httpOnly 쿠키)
- 카카오 장소 검색 프록시 (`GET /api/places/search`, REST 키는 백엔드에만 둡니다)
- 이동 시간 계산, AI 링크 추출 작업
