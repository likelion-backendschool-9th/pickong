# 찜콩 프론트엔드

> 당신의 마침표. 누군가의 "따옴표"가 됩니다

설계 규칙은 저장소 루트의 [`frontend_blueprint.md`](../frontend_blueprint.md)와 [`common_blueprint.md`](../common_blueprint.md)를 따릅니다.

## 실행

```bash
npm ci
npm run dev        # mock API(localhost:4000) + Next.js(localhost:3000)를 함께 실행
```

Node.js 24 이상과 함께 제공되는 npm을 사용합니다. 의존성 복구가 필요하면 `npm ci`로 기존 lockfile을 기준으로 설치합니다.

브라우저에서 http://localhost:3000 을 열면 홈 피드(`/feed`)로 이동합니다. 모바일 폭(390px)에 맞춘 화면이라 개발자 도구의 기기 모드로 보는 것을 권장합니다.

| 명령 | 설명 |
| --- | --- |
| `npm run dev` | mock 서버 + Next 개발 서버 |
| `npm run mock` | mock 서버만 실행 (Node 24의 TypeScript 실행 기능 사용) |
| `npm run mock:stores` | 상가 정보 CSV로 mock 주변 장소(`mocks/fixtures/storePlaces.json`)를 다시 만듦. 실행 중인 mock은 다시 시작해야 반영됨 |
| `npm run test` | Vitest 전체 실행. 단위 테스트와 Mock HTTP 회귀 테스트 포함 |
| `npm run lint` | ESLint + 계층 import 규칙 |
| `npm run typecheck` | TypeScript 검사 |
| `npm run build` | 프로덕션 빌드 |

## Docker 빌드 및 실행

저장소 루트에서 실행합니다. Dockerfile은 Node.js 24 기반이며, 로컬용 `development`와 배포용 `builder` → `runner` 단계로 구성됩니다.
`builder`에서 `npm ci`, 단위 테스트, 프로덕션 빌드를 수행하고, `runner`에서 standalone 서버를 일반 사용자로 실행합니다.

```bash
# 1차: 테스트 및 빌드만 확인
docker build --target builder -t pickong-frontend:build ./frontend

# 2차: 실행 이미지 생성 및 서버 실행 (앞 단계의 빌드 캐시 사용)
docker build -t pickong-frontend ./frontend
docker run --rm -p 3000:3000 pickong-frontend
```

화면은 http://localhost:3000 에서 확인합니다. mock 서버는 이미지에서 실행하지 않습니다.
API 요청을 사용하려면 백엔드가 같은 Docker 네트워크에서 접근 가능해야 합니다.

### Compose로 로컬 개발

저장소 루트에서 실행하면 `compose.yml`과 `compose.override.yml`이 자동으로 병합됩니다.

```bash
docker compose up --build -d
docker compose logs -f frontend mock
docker compose down
```

- 프론트엔드: http://localhost:3000 (Next.js 개발 서버, 소스 변경 자동 반영)
- mock API: http://localhost:4000/api/me (파일 변경 시 재시작, 메모리 데이터 초기화)
- mock 채팅 STOMP: ws://localhost:4000/api/v1/ws (`NEXT_PUBLIC_WS_URL`). 백엔드에 연결할 때는 `ws://localhost:8080/api/v1/ws`로 바꿉니다
- 프론트엔드 `/api/*` 요청은 Docker 네트워크의 `http://mock:4000`으로 전달됩니다.
- 시작할 때 `npm ci`로 lockfile에 맞게 의존성을 설치합니다. 의존성을 변경하면 `docker compose restart frontend`로 반영합니다.
- 컨테이너의 `node_modules`와 `.next`는 전용 볼륨에 보관해 호스트 파일과 분리합니다.

`compose.yml`은 프론트엔드 빌드 설정과 내부 포트만 정의하는 베이스입니다.
로컬 포트 공개, 소스 마운트, 개발 서버 명령, mock 서비스는 `compose.override.yml`에 있습니다.
`compose.prod.yml`은 운영 서버 실행 구성입니다(proxy · frontend · backend · db · redis, [README](../README.md#운영-배포)). 운영 이미지는 GitHub Actions(`.github/workflows/deploy.yml`)가 만들고, 빌드 시 고정되는 값(관리자 사진 PUT 주소, `MEDIA_PUBLIC_HOST`, 네이버 지도, Firebase, `NEXT_PUBLIC_TOSS_CLIENT_KEY`)은 GitHub `production` Environment 변수에서 빌드 인자로 전달합니다. `NEXT_PUBLIC_TOSS_CLIENT_KEY`는 테스트용 Toss 공개 클라이언트 키입니다. `next build` 때 반영되므로 값을 변경하면 프론트 이미지를 다시 빌드해야 합니다. 등록 위치는 [루트 README의 운영 배포 절](../README.md#운영-배포)을 참고하세요.
`runner`는 실행 중에도 `API_BASE_URL`(기본 `http://backend:8080`)을 갖고 있어 `mockOnlyApi()`가 Mock 전용 기능(크리에이터 계좌 · 수익 등)을 막습니다.

배포용 `runner`의 `API_BASE_URL`은 rewrites에 사용되어 **빌드 시 고정**됩니다 (기본 `http://backend:8080`).
운영 설정 시 `build.args.API_BASE_URL`에 백엔드 서비스 주소를 지정하고 주소가 바뀌면 다시 빌드해야 합니다.
로컬 개발 서버는 `environment.API_BASE_URL`을 사용합니다.
Docker Desktop에서 호스트의 mock 서버에 연결하려면 빌드할 때
`--build-arg API_BASE_URL=http://host.docker.internal:4000`을 지정합니다.
로컬 `.env*` 파일은 이미지에 복사하지 않습니다.

### 관리자 사진 저장소 주소

기본 Mock 모드는 별도 설정 없이 사진을 업로드합니다. 실제 저장소(Supabase Storage, S3 호환 API)를 쓰는 환경은 백엔드 `STORAGE_ENDPOINT`와 같은 S3 API 주소를 `NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT`로 공급합니다. 로컬 실제 연동에서는 이 값을 `frontend/.env.local`에 설정합니다.

```dotenv
NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT=https://<프로젝트ID>.storage.supabase.co/storage/v1/s3
MEDIA_PUBLIC_HOST=<프로젝트ID>.supabase.co
```

HTTPS 주소만 설정하며 끝 슬래시, 포트, 쿼리, fragment, 사용자 정보는 허용하지 않습니다. 경로(`/storage/v1/s3`)는 포함합니다. `NEXT_PUBLIC_` 값은 브라우저에 공개되므로 자격 증명을 넣지 않습니다. 조회 URL은 백엔드의 `STORAGE_PUBLIC_BASE_URL`로 만들며, 프론트의 `MEDIA_PUBLIC_HOST`는 Next 이미지 조회에 허용할 공개 버킷 호스트를 지정합니다.

유효한 형태의 S3 PUT 주소를 받아도 설정이 누락되거나 형식이 틀리면 프론트의 `MEDIA_UPLOAD_ORIGIN_UNCONFIGURED` 오류를 표시합니다. 설정된 주소와 발급 주소가 다르면 `MEDIA_INVALID_RESPONSE`로 거부합니다. 두 경우 모두 외부 PUT을 보내기 전에 중단합니다.

운영 값 → GitHub `production` Environment 변수 `NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT` → `deploy.yml`의 `build-args` → `frontend/Dockerfile`의 `builder` 단계 `ARG`·`ENV` → `next build` → 브라우저 번들 순서로 전달합니다. 값이 비어 있으면 배포 워크플로가 이미지를 만들기 전에 실패합니다.

직접 Docker 이미지로 실제 저장소에 연동할 때는 `--build-arg NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT`에도 같은 값을 전달합니다. 이미 빌드된 이미지의 runner에 런타임 환경변수를 추가해도 브라우저 번들은 바뀌지 않습니다. 저장소(Supabase 프로젝트 또는 AWS S3)가 바뀌면 프론트 이미지를 다시 빌드합니다.

## Mock API → 실제 백엔드

- 화면은 항상 `/api/v1/*`로 요청하고, `next.config.ts`의 rewrites가 `API_BASE_URL`(기본 `http://localhost:4000`, mock)로 전달합니다.
- **백엔드에 있는 API만 백엔드로 보내기:** `.env.local`에 `BACKEND_URL=http://localhost:8080`을 넣고 `npm run dev`로 실행합니다 (`.env.local.example` 참고).
  - `next.config.ts`의 `BACKEND_PATHS`에 있는 회원 인증·약관 API, 프로필 상단 `/api/v1/users/:username`과 컬렉션 탭 `/api/v1/users/:username/collections`, 저장 장소 `/api/v1/saved-places`와 저장 장소 사진 `/api/v1/saved-places/**`(#301), `/api/v1/admin/users/**` · `/api/v1/admin/feeds/**` · `/api/v1/admin/reports/**`가 백엔드로 가고, 나머지는 mock으로 갑니다.
  - 저장 장소는 백엔드로 가지만 지도 · 장소 검색은 mock이라, mock 장소(`p-momo` 등)를 저장하면 백엔드가 400 · 404로 거절합니다. 실제 장소로 저장 · 사진까지 확인하려면 아래 `MEMBER_MAP_BACKEND=1`을 함께 씁니다.
  - 백엔드에 새 API가 생기면 `BACKEND_PATHS`에 경로를 추가합니다.
- 재동의 화면(`/terms/consent`)을 mock으로 보려면 `MOCK_RECONSENT=PRIVACY,MARKETING npm run dev`처럼 실행합니다. 지정한 약관이 재동의가 필요한 다음 버전(예: 1.1 → 1.2)으로 바뀐 것으로 나옵니다. 서버의 403 차단은 mock이 흉내 내지 않으므로, 차단 · 이동까지 보려면 백엔드에 `requires_reconsent = true`인 새 버전 행을 넣고 확인합니다.
  - 백엔드 실행 방법은 [`../backend/README.md`](../backend/README.md)를 봅니다. 백엔드의 `FRONTEND_BASE_URL`은 `http://localhost:3000`(기본값)이어야 로그인 후 이 화면으로 돌아옵니다.
- **장소 제보(#311):** `BACKEND_URL`을 설정하면 저장 목록(`/saved-places`), 회원 접수(`/place-submissions`), 관리자 조회·심사(`/admin/place-submissions/**`)가 모두 같은 실제 백엔드를 사용합니다. 승인 결과까지 회원 공개 지도에서 보려면 `MEMBER_MAP_BACKEND=1`도 켭니다. 두 백엔드 환경 변수를 설정하지 않은 기본 Mock 환경은 동일한 Mock 서버에서 접수·심사·공개 지도 조회를 처리합니다. Mock 단독 모드에서 장소 제보를 쓰려면 Mock 회원 로그인 세션이 필요하고, 접수 요청은 CSRF 검증을 탑니다. 로그인하지 않으면 `canSubmitPlace`가 `false`라 내 지도 장소 카드에 제보 안내가 나타나지 않습니다. 로그인한 뒤에도 본인 소유의 활성 CUSTOM · PRIVATE 장소이고 대기 · 승인 제보가 없을 때만 나타나며, 이 조건은 실제 백엔드와 같습니다.
- **전부 백엔드로 보내기:** `API_BASE_URL=http://localhost:8080`을 넣고 `npm run next`로 Next만 실행합니다. 백엔드에 없는 화면은 404가 납니다.
- `http.ts`의 쓰기 요청은 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 자동으로 붙입니다. 관리자 JSON 쓰기는 Spring과 Mock 모두 CSRF를 검사하며 관리자 사진의 바이너리 PUT은 발급 주소로 쿠키 없이 보냅니다.
- mock 데이터는 `mocks/fixtures/`, 응답 규칙은 `mocks/handlers/`에 있습니다. 메모리에만 저장되므로 mock 서버를 다시 시작하면 초기 상태로 돌아갑니다.
- 지도의 주변 장소에는 예시 장소 외에 실제 상가 정보(홍대 · 명동 · 잠실 · 강남 · 성수의 카페 · 음식점 · 소품샵류 · 갤러리 약 2만 4천 곳)가 들어 있습니다. 소상공인시장진흥공단 상가(상권)정보를 `npm run mock:stores`로 변환한 것이고, 업종 기준은 저장소 루트의 `place_category_mapping.md`를 따릅니다. 장소가 많으면 mock도 백엔드처럼 묶음(`clusters`)으로 응답합니다. 성수동 상가 장소에는 화면 확인용 예시 영업시간(24시간 표기, 자정을 넘기지 않음)이 붙어 있습니다.
- 응답 형태가 바뀌면 `src/entities/<엔티티>/api/mapper.ts`에서 흡수합니다. 화면 코드는 도메인 모델만 사용합니다.

### 관리자 사용자·콘텐츠·신고 관리 연동

- `BACKEND_URL`을 설정한 뒤 Next 서버를 다시 시작하면 `/admin/users`, `/admin/contents`의 게시물 탭, `/admin/reports`가 실제 관리자 API를 사용합니다. `/admin/contents` 화면 경로는 그대로이며 게시물 API는 `/api/v1/admin/feeds`입니다.
- Mock과 실제 백엔드 모두 `/admin`에서 별도 관리자 계정으로 로그인합니다. 개발 Mock 계정은 `mock-super-admin`, `mock-operator`, `mock-cs`이며 비밀번호는 `mock-admin`입니다. `GET /admin/auth/me`가 역할을 확인하며 관리자 401은 회원 Refresh Token을 사용하지 않습니다.
- `BACKEND_URL` 없이 Mock의 관리자 로그인, 세션, 역할별 쓰기 및 CSRF 흐름을 확인할 수 있습니다.

지도 관리의 관리자 인증, `/api/v1/admin/places`와 미디어 발급·확인 API도 `BACKEND_URL`을 설정하면 Spring Boot로 전달됩니다. 실제 사진 업로드까지 사용하는 경우 [R2 PUT origin](#관리자-사진-r2-put-origin)을 설정하고 Next를 다시 시작합니다. 활성 SUPER_ADMIN과 OPERATOR에게 쓰기 UI를 열고 CS는 조회만 제공합니다. 로컬 Mock은 `BACKEND_URL` 없이 실행합니다. 기본 포트 4000을 바꾸면 Mock에는 `MOCK_PORT`, Next에는 해당 루프백 주소를 `API_BASE_URL`로 전달합니다.

기본 회원 지도·검색·등록은 Mock을 사용합니다. 저장 장소(`/saved-places`, 사진 포함)는 `BACKEND_URL`만 설정하면 `BACKEND_PATHS`로 백엔드에 갑니다(#301). 격리 검증에서 `BACKEND_URL`과 `MEMBER_MAP_BACKEND=1`을 함께 설정하면 지도 GET·UUID 상세 GET도 실제 백엔드로 전달됩니다. 중앙 `src/proxy.ts`가 메서드와 경로를 고릅니다. 내 장소 만들기(`POST /places`, #312)는 `BACKEND_URL`만 설정해도 백엔드로 가고, 검색 경로는 기존 대상을 유지합니다. 이렇게 만든 장소는 내 지도 목록에는 나오지만 장소 상세(`MEMBER_MAP_BACKEND` 없이) · 설정의 직접 등록한 장소(`/me/places`) · 링크 가져오기(`/import`)는 Mock이라 보이지 않거나 404입니다. 격리 모드의 실제 저장에는 실제 UUID를 사용합니다. Mock 전용 장소·컬렉션 ID는 실제 저장 API에서 지원하지 않습니다. 회원 상세는 공통 응답과 한 화면을 사용하며 백엔드가 제공하지 않는 방문 기록과 개인 기능은 생략합니다.

#### 관리자 지도 브라우저 검증

1. Node.js 24 환경에서 `npm ci`와 `npm run dev`를 실행합니다. Mock에서는 `/admin/places`의 목록, 필터, 상세 이동, 등록·수정·삭제 폼을 검증할 수 있습니다. 지도 SDK가 없는 경우 위도와 경도를 직접 입력합니다.
2. 실제 모드에서는 격리 DB와 승인된 테스트 관리자 계정을 사용합니다. 로컬 HTTP에서는 테스트 백엔드의 `COOKIE_SECURE=false`를 설정합니다. `BACKEND_URL`을 지정하고 Next를 다시 시작한 뒤 `/admin`에서 로그인합니다. [백엔드 실행 가이드](../backend/README.md#관리자-지도-검증과-배포-점검)
3. SUPER_ADMIN 또는 OPERATOR로 사진 없는 장소와 사진 있는 장소를 등록한 뒤 상세에서 사진 표시를 확인합니다. 좌표 이동과 장소 정보 수정 시 사진 유지, 사진 교체·제거, 실패 후 재시도와 중복 제출 방지를 확인합니다. CS로 접속하거나 로그아웃한 뒤 쓰기가 제한되는지 확인합니다. Mock에서 사진을 올릴 때는 Next를 거치는 발급 201 → PUT 200 → 확인 200 → 장소 POST 201 → 상세·이미지 GET 200을 확인합니다.
4. 별도 회원 세션에서 격리 지도 플래그를 켜고 동일 UUID가 생성·이동·삭제되는지 확인합니다. 상세에서 사진, 정기·예외 영업시간과 저장 표시를 확인하며, 삭제 후 공개 지도와 상세에서 제외되는지 검사합니다. 관리자 사진 PUT의 세션 쿠키 생략을 확인하고 검증 기록에는 쿼리를 제거한 경로와 상태만 남깁니다.
5. 종료할 때는 Next와 Mock을 실행한 터미널에서 중단합니다. 직접 시작한 개발 Compose 서비스는 볼륨을 보존하는 `docker compose stop`으로 종료합니다.
- 사용자 응답의 `isCreator: null`은 확인 불가로 표시하며, 탈퇴 상태도 그대로 표시합니다. 유효한 제재마다 `sanctionId`를 사용해 개별 해제합니다. 경고 알림은 발송하지 않습니다.
- 게시물의 `link: null`이면 상세 링크를 만들지 않습니다. 컬렉션 탭은 연동 준비 안내를 표시하며 API를 호출하지 않습니다. 컬렉션 신고는 기각만 가능합니다.
- 처리 성공 및 상태 충돌 시 관리자 목록·신고·게시물·댓글 캐시를 다시 조회합니다. 관리자 대시보드와 크리에이터는 [Frontend Blueprint](../frontend_blueprint.md)의 실행 모드별 연결 규칙을 참고합니다. 회원용 피드 API의 전환은 이번 관리자 연동 범위에 포함하지 않습니다.

#### 관리자 장소 사진 검증

프론트 디렉터리에서 관련 회귀 테스트와 전체 검사를 실행합니다.

```bash
npm run test -- \
  mocks/handlers/adminPlaceMedia.test.ts mocks/handlers/adminPlaceMedia.regression.test.ts \
  mocks/handlers/adminPlaces.test.ts mocks/handlers/adminAuth.test.ts \
  'src/app/(admin)/admin/places/_api/adminPlaceApi.test.ts' \
  'src/app/(admin)/admin/places/_api/adminPlaceUpload.test.ts' \
  'src/app/(admin)/admin/places/_api/adminPlaceUpload.regression.test.ts' \
  'src/app/(admin)/admin/places/_lib/uploadCache.test.ts' \
  src/proxy.test.ts src/adminPlaceRouting.regression.test.ts
npm run test
npm run typecheck
npm run lint
```

두 production build는 기존 `.env.local`이 없는 별도의 로컬 작업 디렉터리에서 실행해 설정과 생성 타입을 분리합니다. 기본 Mock은 `BACKEND_URL`·`API_BASE_URL`·`MEMBER_MAP_BACKEND`와 저장소 주소를 설정하지 않고 `npm run build`를 실행합니다. 아래는 실제 API 라우팅용 빌드 예시입니다. 셸의 `NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT`에는 격리 환경의 저장소 주소 또는 오프라인 검증용 주소를 사용합니다.

```bash
BACKEND_URL=http://localhost:8080 MEMBER_MAP_BACKEND=1 \
  NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT="$NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT" npm run build
```

**STEP 7 검증 기록 (2026-11-30)**

| 검증 | 결과 |
| --- | --- |
| 관련 회귀 | 63/63 통과. 기능·핵심 테스트 범위 41/41, 추가 회귀 22/22. STEP 3 핵심 시나리오 2개 통과 |
| TypeScript · 전체 ESLint | 모두 통과 |
| 기본 Mock · 실제 백엔드 모드 production build | 모두 통과 |
| Next rewrite HTTP · Edge | HTTP에서 업로드부터 장소·이미지 재조회까지 성공했고 원본 바이트가 일치했습니다. PUT 세션 쿠키 생략과 개발 로그 토큰 미노출을 확인했습니다. Edge의 Mock 시나리오 14/14 통과 |
| R2 오프라인 서명 · Spring 주요 통합 테스트 | R2 어댑터의 오프라인 서명과 관리자 미디어·장소·세션 관련 주요 테스트 통과 |
| 전체 프론트 기본 실행 | 505개 중 504 통과, 실패 1, 스킵 0, 종료 코드 1. `src/shared/lib/image.test.ts`의 기존 대용량 Blob 이미지 인코딩 테스트가 기본 5초 제한을 초과 |
| 프론트 진단 재실행 | `npm run test -- --maxWorkers=2 --testTimeout=90000`으로 505/505 통과, 종료 코드 0. 기본 테스트 설정은 기존과 동일 |
| 전체 Gradle 빌드 | 1,546개 중 1,544 통과, 실패 2, 스킵 0, 종료 코드 1 |

Gradle에서 `AdminMediaOwnershipMigrationTest.upgradeKeepsMemberPhotosAndReferencesIncludingExistingOrphans`는 V33 추가 이후 적용 마이그레이션 수가 기대 3건, 실제 4건으로 달라 실패했습니다. `DmStompIntegrationTest.forbiddenDestinations`는 전체 실행에서 WebSocket 정리 중 실패했고 단독 재실행은 1/1 통과했습니다. [마이그레이션 이슈 #250](https://github.com/likelion-backendschool-9th/pickong/issues/250) · [PR #251](https://github.com/likelion-backendschool-9th/pickong/pull/251)

STEP 7 판정은 **CONDITIONAL PASS**입니다. 브라우저 검증은 Mock 환경에서 수행했습니다. 운영 R2 계정 설정값, 실제 R2 업로드·확인 왕복, Spring·R2 연결 브라우저 E2E, 운영 배포, 구형 Mock 쓰기 API의 저장소 외부 소비자는 검증 범위 밖입니다. 실제 R2 검증은 별도로 승인된 환경에서 브라우저 origin·PUT·필수 헤더의 CORS 허용과 공개 조회 주소를 확인합니다. [공통 API와 구형 경로 계약](../common_blueprint.md#511-관리자-지도-장소와-사진)

### 확인해 볼 만한 예시 상황

| 상황 | 방법 |
| --- | --- |
| 사진을 넘기면 장소가 바뀜 · 장소 없는 사진 | 홈 첫 게시물(지민) 사진 1~5 |
| 전체 장소 저장 시 중복 제거 · 새로 저장/기존 연결 구분 | 첫 게시물 → 장소 찜콩 → 전체 장소 |
| 링크 접근 실패 → 텍스트 입력 | `/import`에서 주소에 `private` 포함 |
| 위치 불명확 후보는 자동 저장하지 않음 | `/import`에서 아무 공개 링크 → ‘노을 전망대’ |
| 일정 순서 · 고정 시간 · 계획 완료 | `/plans/plan-1`(계획 중)에서 장소를 끌어 옮기고, 장소를 눌러 고정 시간 적기 → ‘계획 완료’ |
| 방문 기록 · 다른 곳 추가 | 계획 완료 후 ‘방문 기록하기’ → 전체 선택 · ‘다른 곳 추가’ |

## 폴더

```
mocks/          개발용 mock API 서버 (앱 번들에 포함되지 않음)
src/
  app/          라우트 + 페이지 전용 코드 (_components, _lib, _api)
    (main)/(tabs)/   하단 내비게이션이 있는 화면: 홈 · 내 지도 · 컬렉션 · DM · 프로필(일정 탭 포함)
    (main)/(sub)/    뒤로가기 중심의 세부 작업 화면
  widgets/      post-card
  features/     save-place · like-post · bookmark-post · follow-user · place-search · create-custom-place
  entities/     user · place · post · collection · plan (모델 · DTO · mapper · API · queries · 표시 UI)
  shared/       ui · map · api · lib · config
```

## 아직 연결하지 않은 것

- 로그인 · 회원가입 · `proxy.ts` 접근 제어 (mock은 항상 ‘서연’ 계정으로 응답)
- 카카오 지도 SDK: 지금은 `shared/map`의 개념 지도 일러스트. 화면은 `MapView` props만 쓰므로 `shared/map` 안에서 교체합니다. 내 지도의 ‘주변 장소’는 mock의 예시 장소와 상가 정보 장소입니다.
- 일정의 장소 사이 이동 시간은 직선거리로 어림한 참고값입니다. 영업시간은 예시 데이터입니다.
