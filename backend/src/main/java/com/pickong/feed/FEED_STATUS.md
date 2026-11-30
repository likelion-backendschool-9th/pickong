# Feed 모듈 구현 현황

> **이 파일이 피드 작업의 단일 소스**입니다. 진행 현황 · 기술 설계 · 남은 일 · 결정 기록을 여기서 관리합니다.
> 기준: `backend_blueprint.md` 3장 feed(API 목록) · 5장 media, `frontend_blueprint.md` 8.9(사진 업로드)
> 마지막 갱신: 2026-11-29 — dev 기준 #205 · #209 · #210 · #211 · #213 · #221 머지, #226 · #227 · #229 리뷰 중

---

## 0. 한눈에 보기

```
백엔드 API        ██████████  응답 계약 · 공개 범위 · 사진 연결 · 댓글 정렬(#226)
프론트 연결       ████████░░  사진 업로드(#221) 머지, 피드 · 댓글 연결(#227) 리뷰 중
남은 큰 일        카운터 동기화 · 장소 연결(#214) · 지역 필터(#122) · 게시물 id UUID(#200) · 탈퇴 처리(#103)
```

| 상태 | 뜻 |
| :---: | --- |
| ✅ | dev에 머지됨 |
| 🔄 | PR 리뷰 중 |
| ☐ | 시작 전 |

---

## 1. API 구현 현황

### 1.1 게시물

| 상태 | 메서드 | 경로 | 비고 |
| :---: | --- | --- | --- |
| ✅ | GET | `/feeds?tab=following\|recommended&limit=&cursor=` | 로그인 필수. 커서 페이지 `{ feeds, nextCursor, hasNext }`. 공개 범위는 2.1 |
| ☐ | GET | `/feeds?...&region=` | 추천 탭 지역 필터. **지역 저장 형식 결정 필요** (#122, 5장 결정 대기) |
| ✅ | GET | `/feeds/places?tab=` | 피드 지도. 로그인 필수. `{ place, postIds, postCount }` (#211) |
| ✅ | POST | `/feeds` | `{ content(필수), visibility, mediaFileIds(최대 10), placeIds }`. 사진 검증은 2.4 (#213) |
| ✅ | GET | `/feeds/{feedId}` | 비로그인 허용(공유 링크). 볼 수 없으면 404 (#176) |
| ✅ | PUT | `/feeds/{feedId}` | 본인만. 사진 검증은 작성과 같음 (#213) |
| ✅ | DELETE | `/feeds/{feedId}` | 본인만, 하드 삭제, 204 (#185) |
| ✅ | GET | `/users/{username}/feeds?limit=&cursor=` | 프로필 게시물. 비로그인 허용, 관계에 따라 공개 범위 (#186) |
| ☐ | GET | `/me/bookmarked-feeds` | 미구현 |
| ☐ | GET | `/users/{username}/places` | 방문 지도. 백엔드 없음 (프론트는 mock) |

### 1.2 댓글

| 상태 | 메서드 | 경로 | 비고 |
| :---: | --- | --- | --- |
| ✅ | GET | `/feeds/{feedId}/comments?limit=&cursor=` | 최상위 댓글 페이지 + `replyCount`. 작성자 요약 (#210) |
| 🔄 | GET | `...?sort=oldest\|newest` | 정렬 선택, 기본 oldest (#226) |
| ✅ | GET | `/feeds/{feedId}/comments/{commentId}/replies` | 답글 페이지, 오래된순 |
| ✅ | POST | `/feeds/{feedId}/comments` | 201. `parentId`가 있으면 답글 (2단계까지) |
| ✅ | PUT | `/feeds/{feedId}/comments/{commentId}` | 본인만. 삭제된 댓글은 404 (#205) |
| ✅ | DELETE | `/feeds/{feedId}/comments/{commentId}` | 본인만, 소프트 삭제, 204. 이미 삭제됐으면 404 (#205) |

### 1.3 반응

| 상태 | 메서드 | 경로 | 비고 |
| :---: | --- | --- | --- |
| ✅ | POST · DELETE | `/feeds/{feedId}/likes` | 201 · 204, 본문 없음 (#62) |
| ✅ | POST · DELETE | `/feeds/{feedId}/bookmarks` | 201 · 204 (#62) |
| ✅ | POST · DELETE | `/feeds/{feedId}/comments/{commentId}/likes` | 201 · 204 (#63) |

### 1.4 사진 (media 모듈, 피드가 씀)

| 상태 | 메서드 | 경로 | 비고 |
| :---: | --- | --- | --- |
| ✅ | POST | `/media/presigned` | 201 `{ mediaId, uploadUrl, uploadHeaders }` (#168) |
| ✅ | POST | `/media/{mediaId}/confirm` | R2 HEAD로 크기 · 형식 확인 → UPLOADED (#168) |
| ☐ | DELETE | `/media/{mediaId}` | #172 |

---

## 2. 기술 설계

### 2.1 공개 범위 · 열람 규칙

- **한 곳에서 판단:** `Feed.ensureReadable(relation, admin)` + `Visibility.allows(ViewerRelation)`. 관계(`ANONYMOUS · OWNER · FOLLOWER · OTHER`)는 social의 `RelationQueryUseCase.relationOf`가 구함.
  - PUBLIC: 모두 · FOLLOWERS: 본인 + 팔로워 · PRIVATE: 본인
  - 숨김(`hidden_at`)은 본인 · 관리자만 상세로 봄. 삭제(`deleted_at`)는 아무도 못 봄
- **존재를 숨김:** 볼 수 없는 게시물은 모든 API가 404 `FEED_NOT_FOUND`. 그래서 공개 범위 검사를 본인 확인(403)보다 **먼저** 함 (#175 · #176)
- **목록도 같은 규칙** (#186)
  - 팔로잉 탭: 삭제 · 숨김 제외한 내 게시물 + 팔로우한 사람의 PUBLIC · FOLLOWERS
  - 추천 탭: 다른 사람의 PUBLIC만
  - 프로필: `relationOf` → `Visibility.allows`
  - 숨김 게시물은 작성자도 목록에서는 안 보임 (상세로만)
- **신고도 같은 기준** (#187): 신고자가 볼 수 있어야 신고 가능. `FeedAccessQueryUseCase.isReadableBy`는 `FEED_NOT_FOUND`만 false로 바꾸고 다른 오류는 그대로 던짐

### 2.2 게시물 응답 계약 (`FeedResponse`, #209)

프론트 `PostDto` 모양: `{ id, author, photos[{url, placeId}], places[], content, visibility, likeCount, commentCount, isLiked, isBookmarked, createdAt }`

```
컨트롤러 ── FeedUseCase        볼 수 있는 게시물 조회 (공개 범위 검사)
     └──── FeedViewUseCase    화면용 정보 붙이기 (검사 없음)
                └── FeedViewQueryPort ── query/FeedViewQueryAdapter (SQL)
                       작성자 users · 사진 media_files.url · 장소 places · 반응 feed_likes · feed_bookmarks
```

- 목록이어도 **종류별로 IN 조회 한 번씩** → 쿼리 수가 게시물 수와 무관
- `author.id` = `users.public_id`. 내부 순번 `userId`는 내보내지 않음. `nickname` = 이름 ?? 아이디
- `id`는 숫자 id의 **문자열** (경로가 아직 숫자 id, UUID 전환은 #200)
- 사진: 확인 끝난 것(`UPLOADED` · `PROCESSED`)만 `sort_order` 순서
- 장소: 삭제 제외, 비공개 장소는 그 장소 주인이 볼 때만
- 사진별 장소: DB가 게시물 단위(`feed_places`)라 **장소가 1개면 모든 사진에, 여러 개면 `null`** (#155 · #214)
- 댓글 응답(`CommentResponse`, #210)도 같은 작성자 요약 + `postId`. `CommentViewUseCase`가 작성자를 한 번에 조회

### 2.3 댓글

- **소프트 삭제:** `deleted_at`. 살아 있는 답글이 있으면 목록에 "삭제된 댓글"(`content: null`)로 남고, 없으면 목록에서 빠짐
- **수정 · 삭제 검사 순서** (#205): 게시물 열람 가능 → 댓글 소속 → **삭제 여부(404)** → 본인(403). 삭제 확인이 본인 확인보다 먼저라 남의 삭제된 댓글에도 404
  - 관리자가 숨긴 댓글의 작성자 수정은 지금 허용 (신고 처리 정책). 막을지는 #183에서 논의
- **정렬** (#226): 최상위 댓글 `sort=oldest`(기본, `id ASC`, 다음 페이지 = `id > cursor`) · `newest`(`id DESC`, `id < cursor`). 두 쿼리는 조건(`TOP_LEVEL`)을 공유하고 정렬 · 커서 방향만 다름. 답글은 항상 오래된순
- **프론트 조회** (#227): 화면은 평평한 배열을 `parentId`로 나눠 그림. `postApi.comments`가 최상위 페이지를 끝까지 따라가고, `replyCount > 0`인 댓글만 답글 페이지를 **5개씩 동시에** 불러 합침. 정렬마다 캐시를 따로 두고, 삭제 뒤에는 다시 불러옴

### 2.4 사진 업로드와 게시물 연결

```
[프론트]  사진 선택 → [게시] → 본문 확인(비면 업로드 전에 막음)
          → 사진마다: canvas 다시 그리기(EXIF 제거 · 압축) → presigned → R2에 PUT → confirm
          → POST /feeds { content, visibility, mediaFileIds }
[백엔드]  중복 400 → media 확인(소유자 전부 → 상태) → 다른 게시물 사용 409 → 저장
```

| 단계 | 내용 |
| --- | --- |
| 압축 (#221) | 긴 변 1440px(피드 480px × 3배), WebP 0.8(못 만들면 JPEG 0.82), 1MB 넘으면 품질 0.7 → 0.6 → 크기 0.8배씩 최대 3번, 10MB 넘으면 거절. 재시도 순서는 `encodeWithinTarget` 순수 함수로 테스트 |
| EXIF | canvas로 다시 그리면 GPS · 기기 정보가 모두 빠짐. 회전(`imageOrientation: from-image`)은 먼저 적용 |
| Presigned PUT (#168) | 5분, `Content-Type` · `Content-Length` · `If-None-Match: *`가 서명에 들어감 → 같은 주소로 다시 올리면 412 |
| 저장소 PUT | 우리 API가 아니라 `http`(쿠키 · CSRF) 대신 `fetch`로 받은 헤더만. `Content-Length`는 브라우저가 채움 |
| 확인 | R2 HEAD로 실제 크기 · 형식 비교 → 다르면 FAILED |
| 게시물 연결 (#213) | 중복 400 `FEED_PHOTO_DUPLICATED` → `MediaAttachmentUseCase.ensureAttachable`(사진 행을 **id 순서로 잠금**, 없는 · 남의 사진 404, 실패 409, 확인 전 400) → 다른 게시물 사용 409 `FEED_PHOTO_IN_USE`(수정 중인 자기 게시물 사진은 허용) |
| 소유자 → 상태 순서 | **모든 사진의 소유자를 먼저** 확인한 뒤 상태를 봄. 사진마다 이어서 보면 남의 사진 id가 섞였는지 응답 차이로 드러남 (#213 리뷰) |
| DB 제약 (V25) | `feed_photos.media_file_id` → `media_files` FK(`RESTRICT`) + UNIQUE (한 사진 = 게시물 하나) |
| V25 기존 데이터 정리 | 없는 사진 → 작성자 ≠ 사진 주인 → PENDING · FAILED → 남은 중복은 먼저 연결한 것만. **중복 정리를 맨 뒤에** 둬야 정상 연결이 지워지지 않음. 연결 행만 지우고 사진 기록은 남김 (`FeedPhotosMediaFkMigrationTest`) |
| 작성 실패 후 재시도 (#221) | `MEDIA_*` · `FEED_PHOTO_*`면 올린 사진을 버리고 새로 올림. `FEED_PHOTO_IN_USE`는 "이미 게시됐을 수 있어요" 안내 |
| 버킷 | **피드 · DM 따로, 둘 다 비공개로 전환 예정** (11-29). 피드 사진은 게시물 응답을 만들 때 1시간 서명 GET 주소(시간 단위로 맞춰 캐시, `next/image` 최적화 끔, #231). DM은 고정 주소 + 302(#230). 전환 전까지는 공개(r2.dev, 무작위 UUID 이름 → 추측 불가, 주소가 새면 열림) |
| R2 권한 · CORS | 앱 키는 **객체 읽기 · 쓰기만** (버킷 설정 변경 403, 의도된 최소 권한). CORS는 대시보드에서 `localhost:3000` · `PUT, GET` · `content-type, if-none-match` 허용 (운영 도메인은 #174) |
| 화면 표시 | `next/image`는 `MEDIA_PUBLIC_HOST`(R2 공개 주소 호스트) **하나만** 허용. `*.r2.dev`처럼 넓히면 남의 버킷 사진까지 변환해 줌 |

### 2.5 삭제 정책

- **본인 삭제 = 하드 삭제.** 댓글 · 반응 · 사진 연결 · 장소 연결은 V4의 `ON DELETE CASCADE`. 신고는 접수 때 스냅샷으로 남음 (#185)
- **탈퇴 회원 게시물** = 30일 유예 중 숨김, 익명화 때 `deleted_at` 소프트 삭제 (#103)
- 하드 삭제 · 수정으로 연결이 끊긴 사진의 R2 파일 정리는 #171 (신고된 사진은 제외)

### 2.5-1 화면 숫자 (#229)

| 숫자 | 방식 | 이유 |
| --- | --- | --- |
| 프로필 "게시물 N" (`users.feed_count`) | 미리 세어 저장. feed가 작성 +1 · 본인 삭제 -1을 `UserCounterUseCase`로 요청 | 숫자의 주인이 user라 user가 feed를 세면 의존이 거꾸로(6.2). 팔로워 수와 같은 방식 |
| 피드 카드 "댓글 N개" (`commentCount`) | 보여 줄 때 셈 (`FeedViewQueryAdapter`, 페이지마다 `GROUP BY` 한 번) | 게시물과 댓글이 같은 feed 모듈. 틀어질 일이 없음 |
| 좋아요 · 북마크 수 | 미리 세어 저장 (반응 API가 갱신) | 이미 맞게 갱신됨 |

- 게시물 수는 삭제되지 않은 게시물을 공개 범위 · 숨김과 상관없이 셈. V26이 그동안 틀어진 값을 한 번 맞춤
- 댓글 수는 삭제 · 숨김을 뺀 댓글과 답글. `feeds.comment_count` 컬럼은 쓰지 않음
- V27: `comments`에 `(feed_id, id)` · `(parent_id, id)` 인덱스 (그전에는 인덱스가 없어 전체를 훑었음)

### 2.6 프론트 연결 (`frontend/next.config.ts`의 `BACKEND_PATHS`)

`BACKEND_URL`을 정하면 아래 경로만 백엔드로, 나머지는 mock으로 감 (`USE_MOCK` 분기 없음)

| 경로 | 상태 |
| --- | --- |
| `/feeds`, `/feeds/:id`(지도 포함), `/feeds/:id/likes`, `/bookmarks`, `/users/:username/feeds`, `/media/:path*` | 🔄 #227 |
| `/feeds/:id/comments`, `/feeds/:id/comments/:path*` | 🔄 #227 |
| `/users/:username/places` (방문 지도) | mock (백엔드 없음) |

- mock은 백엔드와 **같은 계약 · 오류 코드**를 유지함 (사진 업로드 흐름, 본문 필수, 댓글 페이지 · 정렬 · 삭제 규칙)
- 프로필 게시물 탭 · 방문 기록은 피드 목록과 같은 무한 스크롤(`useInfiniteQuery`, `shared/lib/useLoadMore`)
- 로컬 실행: 백엔드 `docker compose up -d db` + `./gradlew bootRun`(Flyway가 V1~ 적용), 프론트 `.env.local`에 `BACKEND_URL` · `MEDIA_PUBLIC_HOST`

### 2.7 모듈 경계 (blueprint 6.1 · 6.2)

- feed → user · social · place · media는 **in-port로만** (`RelationQueryUseCase`, `MediaAttachmentUseCase` 등)
- 다른 모듈 테이블(users · media_files · places · follows)은 `adapter/out/persistence/query/`의 SQL로만 읽음 (`FeedViewQueryAdapter`, `FeedPlaceQueryAdapter`)

---

## 3. 남은 작업 (우선순위 순)

| 순서 | 이슈 | 내용 | 왜 |
| :---: | --- | --- | --- |
| 🔄 | #184 → #229 | **화면 숫자**: 게시물 수는 작성 +1 · 본인 삭제 -1(+ V26 보정), 댓글 수는 보여 줄 때 셈, comments 인덱스(V27) | 화면 숫자가 항상 0이었음 |
| 2 | #214 | 장소 연결 검증 + `feed_places` FK, `placeIds`를 장소 공개 id로 | 사진과 같은 정합성 문제. 사진별 장소 · GPS 추천의 선행 |
| 3 | #122 | 추천 탭 지역 필터 | 지역 저장 형식 결정 필요 (5장) |
| 4 | (새 이슈) | 사진 EXIF GPS로 장소 추천 (`_local/exif-metadata.md`) | #214 다음. 좌표 → 근처 장소 찾는 방법 결정 필요 |
| 5 | #200 | 게시물 경로 · 응답 id를 `public_id`(UUID)로 | 숫자 id 노출 · 순서 추측 |
| 6 | #103 | 탈퇴 회원 게시물 숨김 → 소프트 삭제 | |
| 7 | #231 | 피드 버킷 비공개 + 사진 1시간 서명 주소 (media 공통 코드는 #230과 조율) | 공개 → 비공개 전환 뒤에도 예전 주소가 열림 |
| 8 | #171 · #172 · #182 · #174 | 사진 정리 스케줄러 · 삭제 API · 서버 이미지 처리 · 운영 R2 | |
| 9 | #179 · #183 | 차단, 볼 수 없게 된 글의 내 댓글 정책 | 논의 |
| - | 후속 | 댓글 "답글 N개 보기", HEIC 변환, 큰 사진 디코딩 메모리, 동시 사진 연결 테스트 | |

---

## 4. 결정 기록

| 날짜 | 결정 | 근거 |
| --- | --- | --- |
| 11-27 | 볼 수 없는 게시물은 모든 API가 404, 공개 범위 검사가 본인 확인보다 먼저 | 존재 숨김 (#176) |
| 11-28 | 추천 탭 = 다른 사람의 PUBLIC만, 팔로워 공개 글은 팔로잉 탭에서만 | `_local/algorithm-plan.md` (#186) |
| 11-28 | 피드 목록 · 지도 로그인 필수, 상세 · 프로필만 비로그인 | 앱 흐름 시작 → 로그인 → 피드 (#186) |
| 11-28 | 본인 게시물 삭제는 하드 삭제, 탈퇴는 소프트 삭제 | 신고는 스냅샷으로 보존 (#185) |
| 11-29 | 관리자가 숨긴 댓글의 작성자 수정은 이번에 막지 않음 | 신고 처리 정책과 충돌, #183 논의 (#205) |
| 11-29 | 사진 한 장 = 게시물 하나 (FK · UNIQUE) | 한쪽 삭제 시 다른 쪽 사진 깨짐 (#213) |
| 11-29 | 게시물 본문 필수 유지 | 백엔드 `@NotBlank`, 프론트가 업로드 전에 막음 (#221) |
| 11-29 | 압축 1440px · WebP · 1MB 목표 | 피드 480px × 3배 (#221) |
| 11-29 | 댓글 기본 오래된순 + 최신순 선택 | 입력창이 아래인 화면, 비용 차이 없음 (#226) |
| 11-29 | 공유 · 운영 DB 없음, 각자 로컬 Docker DB + 테스트는 Testcontainers | V25 데이터 확인 중 확인 (#213) |
| 11-29 | 게시물 수는 저장(작성 · 삭제 때 갱신), 댓글 수는 보여 줄 때 셈 | 모듈 의존 방향(6.2)과 같은 모듈 여부 (#229) |
| 11-29 | **R2 버킷은 피드 · DM 따로, 둘 다 비공개.** DM은 #230, 피드는 사진을 1시간 서명 주소로(#231) | 공개 버킷은 팔로워 공개 · 비공개 사진이 주소만으로 보이고, 공개 → 비공개 전환 뒤에도 예전 주소가 열림. 서명은 서버 계산만이라 0원, 다시 받는 읽기 요청도 무료 한도 안 |

---

## 5. 결정 대기

### 지역 필터 (#122): 지역을 어떤 형식으로 언제 저장할지

```
프론트가 보내는 값   "서울특별시 강남구 삼성동" (트리 경로, 여러 개면 쉼표)
places.region       채우는 코드 없음 → 전부 비어 있음 (#216 관리자 장소 등록도 채우지 않음)
mock 장소 지역      "성수동"처럼 동네 이름만 → mock에서도 지금 필터가 거의 안 걸림
```

정할 것: ① 저장 형식(전체 이름 경로 / 짧은 이름) ② 언제 채울지(장소 등록 시 주소에서 / 좌표 역지오코딩) ③ 필터 기준(`places.region` 앞부분 일치 / 주소 앞부분 일치)

---

## 6. 완료 이력

| PR | 내용 |
| --- | --- |
| #62 · #63 | 피드 · 댓글 좋아요, 북마크 |
| #85 · #107 · #109 | JWT 연동, 요청의 `userId`를 로그인 사용자로 교체 |
| #92 | 피드 목록 커서 페이지 |
| #135 | 피드 지도 장소 목록 |
| #154 | 피드 무한 스크롤 (프론트) |
| #159 | `follows` 테이블(V20) |
| #168 | 사진 업로드 API, `media_files`(V21) |
| #176 | 게시물 단건 공개 범위 검사 |
| #185 | 본인 삭제 하드 삭제 유지 + 204 |
| #186 | 목록 공개 범위, 피드 지도 로그인 필수 |
| #187 | 신고 공개 범위를 열람 기준과 맞춤 |
| #205 | 삭제된 댓글 수정 · 재삭제 차단 |
| #209 | 게시물 응답 `PostDto` 모양 (`FeedViewUseCase`) |
| #210 | 댓글 응답 작성자 · `postId` |
| #211 | 피드 지도 응답 `FeedPlaceDto` 모양 |
| #213 | 게시물 사진 연결 검증, V25 FK · UNIQUE · 기존 데이터 정리 |
| #221 | 사진 업로드 프론트 (압축 · EXIF 제거 · 재시도 · mock) |
| 🔄 #226 | 댓글 정렬 |
| 🔄 #227 | 피드 · 댓글 프론트 연결 (#222 · #224 내용 포함) |
| 🔄 #229 | 프로필 게시물 수 · 피드 댓글 수, comments 인덱스 |
