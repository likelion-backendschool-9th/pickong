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

운영 주소는 https://pickong.newlecture.com 입니다. 여러 팀이 같이 쓰는 서버라 우리는 `127.0.0.1:3014` 하나만 엽니다. 서버의 호스트 프록시가 HTTPS를 끝내고 이 포트로 넘겨 줍니다.

```
호스트 프록시(443) → proxy(nginx, 3014) ─┬─ /api/v1/ws (채팅 WebSocket) → backend:8080
                                          └─ 나머지 (화면 · /api/*)      → frontend:3000 → (rewrites) backend:8080
backend → db(PostGIS) · redis      ※ 바깥에 포트를 여는 건 proxy뿐
```

**처음 한 번 (서버에서):**

```bash
git clone <저장소 주소> pickong && cd pickong && git checkout dev
cp .env.prod.example .env               # DB 비밀번호 · 프론트 빌드 값
cp backend/.env.example backend/.env    # JWT_SECRET · 소셜 로그인 · 저장소 · 외부 API 키
docker compose -f compose.yml -f compose.prod.yml up -d --build
```

**업데이트:** `git pull` 후 같은 `up -d --build`를 실행합니다. `-f` 두 개를 꼭 붙입니다. 빼면 `compose.override.yml`이 합쳐져 개발 모드(mock · bootRun)로 뜹니다.

**확인:** `docker compose -f compose.yml -f compose.prod.yml ps`(전부 running · healthy), `curl -fsS http://127.0.0.1:3014/api/v1/actuator/health`

**외부 콘솔에 운영 도메인 등록:** 카카오 · Google 로그인 Redirect URI(`https://pickong.newlecture.com/api/v1/auth/oauth2/callback/kakao`, `.../google`), 네이버 지도 Web 서비스 URL. 웹 푸시는 Firebase Cloud Messaging만 쓰고 Firebase 로그인은 쓰지 않아 승인 도메인 등록이 필요 없습니다.

`FRONTEND_BASE_URL` · `COOKIE_SECURE` · DB · Redis 주소는 `compose.prod.yml`이 넣으므로 `backend/.env`의 값은 쓰이지 않습니다.

## 필요한 도구

- Node.js 24 이상 (mock 서버가 TypeScript를 바로 실행합니다)
- JDK 21
