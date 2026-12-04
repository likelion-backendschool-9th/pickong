# Feed 모듈 구현 현황

> **이 파일이 피드 작업의 단일 소스**입니다. 진행 현황 · 기술 설계 · 남은 일 · 결정 기록을 여기서 관리합니다.
> 기준: `backend_blueprint.md` 3장 feed(API 목록) · 5장 media, `frontend_blueprint.md` 8.9(사진 업로드)
> 마지막 갱신: 2026-12-04 — 탈퇴 익명화 때 게시물 소프트 삭제 · 탈퇴한 사용자 댓글 표시(#103), 활동 중이 아닌 작성자의 게시물 숨기기(#103 PR A), 신고용 게시물 모습 in-port · 증거 사진 보존(#362), HEIC 변환 하지 않기로 함(#233), 숨김 게시물을 게시물 수에서 빼기(#233)

---

## 0. 한눈에 보기

```
백엔드 API        ██████████  응답 계약 · 공개 범위 · 사진 연결 · 댓글 정렬(#226)
프론트 연결       █████████░  사진 업로드(#221) · 피드 · 댓글 연결(#227) 머지. 사진별 장소 보내기는 #214 뒤 프론트 PR
남은 큰 일        사진별 장소(#214) · 사진 서명 주소(#231) · 게시물 id UUID(#200) · 후속 모음(#233) · 지역 필터 보류(#122)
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
| 🔄 | POST | `/feeds` | `{ content(필수), visibility, photos: [{ mediaFileId, placeId }](최대 10) }`. 사진 검증은 2.4 (#213), 사진별 장소는 2.4-1 (#214). 예전 `mediaFileIds`도 받음(장소 없음, 프론트 전환 후 제거) |
| ✅ | GET | `/feeds/{feedId}` | 비로그인 허용(공유 링크). 볼 수 없으면 404 (#176) |
| 🔄 | PUT | `/feeds/{feedId}` | 본인만. 사진 · 사진별 장소를 통째로 다시 받음. 검증은 작성과 같음 (#213 · #214) |
| ✅ | DELETE | `/feeds/{feedId}` | 본인만, 하드 삭제, 204 (#185) |
| ✅ | GET | `/users/{username}/feeds?limit=&cursor=` | 프로필 게시물. 비로그인 허용, 관계에 따라 공개 범위 (#186) |
| ☑ | GET | `/me/bookmarked-feeds` | 내 북마크 목록. 내 프로필 북마크 탭 (#420) |
| 🔄 | GET | `/users/{username}/places` | 프로필 방문 지도. 로그인 필수. 피드 지도와 같은 `{ place, postIds, postCount }`, 프로필 게시물과 같은 공개 범위 (#360) |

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
| ✅ | POST | `/media/presigned` | 201 `{ mediaId, uploadUrl, uploadHeaders }` (#168). 회원당 10분 30번 · 24시간 200번, 넘으면 429 `UPLOAD_LIMIT_EXCEEDED` (#354) |
| ✅ | POST | `/media/{mediaId}/confirm` | 저장소 HEAD로 크기 · 형식 확인 → UPLOADED (#168) |
| ✅ | DELETE | `/media/{mediaId}` | #172 |

---

## 2. 기술 설계

### 2.1 공개 범위 · 열람 규칙

- **한 곳에서 판단:** `Feed.ensureReadable(relation, admin)` + `Visibility.allows(ViewerRelation)`. 관계(`ANONYMOUS · OWNER · FOLLOWER · OTHER · BLOCKED`)는 social의 `RelationQueryUseCase.relationOf`가 구함.
  - **차단 (#235 · #237):** 둘 중 누가 차단했든 `BLOCKED` → 공개 범위와 상관없이 404. 목록(추천 · 팔로잉 탭, 피드 지도, 프로필, 댓글 · 답글)에서도 서로 빠짐. 자세한 규칙은 backend_blueprint social 절
  - PUBLIC: 모두 · FOLLOWERS: 본인 + 팔로워 · PRIVATE: 본인
  - 숨김(`hidden_at`)은 본인 · 관리자만 상세로 봄. 삭제(`deleted_at`)는 아무도 못 봄
- **존재를 숨김:** 볼 수 없는 게시물은 모든 API가 404 `FEED_NOT_FOUND`. 그래서 공개 범위 검사를 본인 확인(403)보다 **먼저** 함 (#175 · #176)
- **목록도 같은 규칙** (#186)
  - 팔로잉 탭: 삭제 · 숨김 제외한 내 게시물 + 팔로우한 사람의 PUBLIC · FOLLOWERS
  - 추천 탭: 다른 사람의 PUBLIC만
  - 프로필: `relationOf` → `Visibility.allows`. 방문 지도(#360)도 같은 공개 범위
  - 숨김 게시물은 작성자도 목록에서는 안 보임 (상세로만)
- **신고도 같은 기준** (#187): 신고자가 볼 수 있어야 신고 가능. `FeedAccessQueryUseCase.isReadableBy`는 `FEED_NOT_FOUND`만 false로 바꾸고 다른 오류는 그대로 던짐

### 2.2 게시물 응답 계약 (`FeedResponse`, #209)

프론트 `PostDto` 모양: `{ id, author, photos[{url, placeId}], places[], content, visibility, likeCount, commentCount, isLiked, isBookmarked, createdAt }`

```
컨트롤러 ── FeedUseCase        볼 수 있는 게시물 조회 (공개 범위 검사)
     └──── FeedViewUseCase    화면용 정보 붙이기 (검사 없음)
                └── FeedViewQueryPort ── query/FeedViewQueryAdapter (SQL)
                       작성자 users · 사진 media_files.storage_key(서명 주소로) · 장소 places · 반응 feed_likes · feed_bookmarks
```

- 목록이어도 **종류별로 IN 조회 한 번씩** → 쿼리 수가 게시물 수와 무관
- `author.id` = `users.public_id`. 내부 순번 `userId`는 내보내지 않음. `nickname` = 이름 ?? 아이디
- `id`는 숫자 id의 **문자열** (경로가 아직 숫자 id, UUID 전환은 #200)
- 사진: 확인 끝난 것(`UPLOADED` · `PROCESSED`)만 `sort_order` 순서. 주소는 `storage_key`로 만든 **1시간 서명 주소**(30분 단위로 같은 주소, #231). 저장된 공개 주소(`media_files.url`)는 게시물 응답에서 안 씀
- 장소: 삭제 제외, 비공개 장소는 그 장소 주인이 볼 때만
- 사진별 장소 (#214): `photos[].placeId` = 그 사진에 붙인 장소. 게시물 장소와 같은 기준으로 삭제된 장소 · 남의 비공개 장소는 `null`
- 댓글 응답(`CommentResponse`, #210)도 같은 작성자 요약 + `postId`. `CommentViewUseCase`가 작성자를 한 번에 조회

### 2.3 댓글

- **소프트 삭제:** `deleted_at`. 살아 있는 답글이 있으면 목록에 "삭제된 댓글"(`content: null`)로 남고, 없으면 목록에서 빠짐
- **수정 · 삭제 검사 순서** (#205): 게시물 열람 가능 → 댓글 소속 → **삭제 여부(404)** → 본인(403). 삭제 확인이 본인 확인보다 먼저라 남의 삭제된 댓글에도 404
- **숨긴 댓글** (#233): 목록 · 답글 · 댓글 하나 조회에 자리를 남기고(`hidden: true`), 작성자 본인 · 관리자가 아니면 `author` · `content`가 null. 답글은 그대로 보임. 새 답글 · 좋아요 · 수정은 400 `COMMENT_HIDDEN`, 작성자 삭제는 허용, 삭제가 숨김보다 우선
- **정렬** (#226): 최상위 댓글 `sort=oldest`(기본, `id ASC`, 다음 페이지 = `id > cursor`) · `newest`(`id DESC`, `id < cursor`). 두 쿼리는 조건(`TOP_LEVEL`)을 공유하고 정렬 · 커서 방향만 다름. 답글은 항상 오래된순
- **프론트 조회** (#227 → #233): 최상위 댓글은 **20개씩 무한 스크롤**(`useComments`, 정렬마다 캐시), 답글은 접어 두고 **"답글 N개 보기"를 누를 때만** 20개씩 불러옴(`useReplies`, "답글 더 보기"). 예전에는 최대 1,000개 + 모든 답글을 한 번에 불러와 넘으면 말없이 잘렸음
  - 방금 쓴 최상위 댓글은 정렬과 상관없이 맨 위, 답글을 쓰면 그 댓글의 답글을 펼침. 원래 자리 페이지에서 같은 댓글이 또 와도 `flattenComments`가 id로 한 번만 보여 줌
  - 페이지 계산(맨 위 넣기 · 끝에 넣기 · 수정 · 삭제 · 답글 수)은 `entities/post/commentUtils.ts` 순수 함수 + 테스트. 삭제 뒤에는 지금처럼 다시 불러옴

### 2.4 사진 업로드와 게시물 연결

```
[프론트]  사진 선택 → [게시] → 본문 확인(비면 업로드 전에 막음)
          → 사진마다: canvas 다시 그리기(EXIF 제거 · 압축) → presigned → 저장소에 PUT → confirm
          → POST /feeds { content, visibility, photos: [{ mediaFileId, placeId }] }
[백엔드]  중복 400 → media 확인(소유자 전부 → 상태) → 다른 게시물 사용 409 → 장소 확인(2.4-1) → 저장
```

| 단계 | 내용 |
| --- | --- |
| 압축 (#221) | 긴 변 1440px(피드 480px × 3배), WebP 0.8(못 만들면 JPEG 0.82), 1MB 넘으면 품질 0.7 → 0.6 → 크기 0.8배씩 최대 3번, 10MB 넘으면 거절. 재시도 순서는 `encodeWithinTarget` 순수 함수로 테스트 |
| EXIF | canvas로 다시 그리면 GPS · 기기 정보가 모두 빠짐. 회전(`imageOrientation: from-image`)은 먼저 적용 |
| Presigned PUT (#168) | 5분, `Content-Type` · `Content-Length` · `If-None-Match: *`가 서명에 들어감 → 같은 주소로 다시 올리면 412 (AWS S3 · R2). **Supabase는 이 조건을 무시해 5분 안에는 같은 크기 · 종류로 덮어써짐** (12-01 확인) |
| 저장소 PUT | 우리 API가 아니라 `http`(쿠키 · CSRF) 대신 `fetch`로 받은 헤더만. `Content-Length`는 브라우저가 채움 |
| 확인 | 저장소 HEAD로 실제 크기 · 형식 비교 → 다르면 FAILED |
| 게시물 연결 (#213) | 중복 400 `FEED_PHOTO_DUPLICATED` → `MediaAttachmentUseCase.ensureAttachable`(사진 행을 **id 순서로 잠금**, 없는 · 남의 사진 404, 실패 409, 확인 전 400) → 다른 게시물 사용 409 `FEED_PHOTO_IN_USE`(수정 중인 자기 게시물 사진은 허용) |
| 소유자 → 상태 순서 | **모든 사진의 소유자를 먼저** 확인한 뒤 상태를 봄. 사진마다 이어서 보면 남의 사진 id가 섞였는지 응답 차이로 드러남 (#213 리뷰) |
| DB 제약 (V25) | `feed_photos.media_file_id` → `media_files` FK(`RESTRICT`) + UNIQUE (한 사진 = 게시물 하나) |
| V25 기존 데이터 정리 | 없는 사진 → 작성자 ≠ 사진 주인 → PENDING · FAILED → 남은 중복은 먼저 연결한 것만. **중복 정리를 맨 뒤에** 둬야 정상 연결이 지워지지 않음. 연결 행만 지우고 사진 기록은 남김 (`FeedPhotosMediaFkMigrationTest`) |
| 작성 실패 후 재시도 (#221) | `MEDIA_*` · `FEED_PHOTO_*`면 올린 사진을 버리고 새로 올림. `FEED_PHOTO_IN_USE`는 "이미 게시됐을 수 있어요" 안내 |
| 저장소 | **Supabase Storage (S3 호환 API)**, 나중에 AWS S3로 이전(설정값만 바꿈). 버킷 `public-images`(공개, 관리자 장소 사진) · `feed-images`(비공개, 게시물) · `dm-images`(비공개, 채팅) (12-01) |
| 게시물 사진 보기 | 게시물 응답의 `photos[].url`은 1시간 서명 GET 주소(30분 단위로 맞춰 캐시, `next/image` 최적화 끔, #231). 오래 남는 곳(채팅 게시물 카드 · 링크 미리보기)은 고정 주소 `GET /feeds/{id}/cover` → 302. DM 사진은 고정 주소 + 302(#230) |
| 키 · CORS | S3 Access Key는 모든 버킷 · RLS를 건너뛰는 서버 전용 키(백엔드 `.env`만). CORS는 Supabase가 모든 출처를 허용해 따로 설정하지 않음 |
| 크기 | 세 버킷 모두 최대 1MB(1,048,576바이트, 12-02 확인). 넘으면 PUT 413. 프론트 압축 목표(`TARGET_BYTES` 1MB)와 같음. 끝까지 줄여도 1MB를 넘는 사진은 413으로 실패함 |
| 화면 표시 | `next/image`는 `MEDIA_PUBLIC_HOST`(공개 버킷 호스트)의 공개 사진 경로만 허용. 서명 주소는 `X-Amz-Signature` 쿼리로 알아보고 최적화를 건너뜀 |

### 2.4-1 사진별 장소 (#214)

```
요청      photos: [{ mediaFileId: 12, placeId: "장소 UUID" }, { mediaFileId: 13, placeId: null }]
확인      place in-port PlaceLinkUseCase.resolveLinkable (feed → place, 6.2)
            삭제 안 됨 + (공개 이거나 내가 만든 장소) → 공개 id → 내부 id
            하나라도 아니면 404 PLACE_NOT_FOUND (없는 장소 · 삭제 · 남의 비공개 모두 같은 응답 → 존재 숨김)
저장      feed_photos.place_id  사진마다 (원본, V38)
          feed_places           사진들의 장소를 중복 없이 (지도 · 장소 저장 · 응답이 게시물 단위로 읽음)
```

- 같은 장소를 여러 사진에 붙여도 됨 (게시물 장소에는 한 번)
- 내 비공개 장소는 공개 글에 붙일 수 있음. 다른 사람에게는 그 장소만 안 보임(`placeId: null`, `places`에서 빠짐)
- 수정은 사진 · 장소를 통째로 다시 받음 → 그새 삭제되거나 남의 비공개가 된 장소를 다시 보내면 404 (빼고 보내야 저장)
- V38: 없는 장소를 가리키던 `feed_places` 정리 + FK, 장소가 1개뿐인 기존 게시물은 모든 사진에 그 장소를 채움 (예전 응답과 같게)
- 사진 없이 본문만 올리기 · 게시물 장소는 후속 (#233). `feed_places`를 그대로 둬서 바로 붙일 수 있음
- 프론트는 아직 사진별 장소를 보내지 않음(장소 검색이 mock). 백엔드 장소 검색 연결 뒤 같이 바꿈

### 2.4-2 사진 · 텍스트 항목 (#308)

```
요청      content: "게시물 본문", splitContent: true,
          items: [{ type: PHOTO, mediaFileId: 101, placeId: "카페", caption: "라떼" },
                  { type: NOTE, placeId: "식당", text: "웨이팅 2시간" },
                  { type: PHOTO, mediaFileId: 102, placeId: "카페", caption: "디저트" }]
저장      feed_photos  sort_order 0 · 2, caption       (V49)
          feed_notes   sort_order 1, content            (V49)
          feed_places  카페 · 식당 (항목 장소를 중복 없이)
응답      items: [PHOTO, NOTE, PHOTO] (sort_order 순서), splitContent, photos[].caption
```

- 장소는 항목마다 붙이는 속성. 장소가 같아도 항목을 묶지 않음 (같은 장소 사진마다 본문이 다를 수 있음)
- 사진 10장 · 텍스트 10개 따로 셈. 텍스트 글 필수. 한마디 · 텍스트 500자
- 본문 나누기 끔 → 게시물 본문 필수, 한마디 거절 / 켬 → 게시물 본문 · 한마디 선택, 글이 하나도 없으면 400
- 같은 본문 · 장소를 여러 사진에 쓰는 불편은 프론트의 '이전 한마디 · 장소 가져오기'(글자만 복사)로 해결

### 2.5 삭제 정책

- **본인 삭제 = 하드 삭제.** 댓글 · 반응 · 사진 연결 · 장소 연결은 V4의 `ON DELETE CASCADE`. 신고는 접수 때 스냅샷으로 남음 (#185). 스냅샷 글은 본문 + 한마디 + 텍스트(#362), 사진은 `report_media`로 처리 전까지 보존(#362)
- **활동 중이 아닌 작성자의 게시물** (탈퇴 유예 · 탈퇴 · 정지 · 영구 정지) = 남에게 숨김, 본인 · 관리자는 봄 (#103 PR A, 상세 · 목록 · 프로필 · 지도). 익명화하면 `deleted_at` 소프트 삭제 + 사진 연결을 끊어 정리 스케줄러가 파일 삭제(처리 대기 신고의 증거는 남음), 탈퇴 유예 · 탈퇴 회원의 댓글은 "탈퇴한 사용자", 좋아요 · 북마크는 남김 (#103). 볼 수 없게 된 게시물의 내 댓글 · 반응은 지울 수 없음 (#233 결정)
- 하드 삭제 · 수정으로 연결이 끊긴 사진은 정리 스케줄러가 지움 (#171, 매일 04:15, 만든 지 24시간 지난 미연결 `FEED` 사진의 기록 · 저장소 파일). 신고된 게시물 사진은 신고 접수 때 `report_media`에 기록하고, 처리 대기 신고의 사진은 정리 스케줄러 · 사진 삭제 API가 지우지 않음 (#362, 접수 후 최대 90일)

### 2.5-1 화면 숫자 (#229)

| 숫자 | 방식 | 이유 |
| --- | --- | --- |
| 프로필 "게시물 N" (`users.feed_count`) | 미리 세어 저장. feed가 작성 +1 · 본인 삭제 -1 · 공개 범위 변경(나만 보기 ↔ 그 밖) · 관리자 숨김과 해제 ±1을 `UserCounterUseCase`로 요청 | 숫자의 주인이 user라 user가 feed를 세면 의존이 거꾸로(6.2). 팔로워 수와 같은 방식 |
| 피드 카드 "댓글 N개" (`commentCount`) | 보여 줄 때 셈 (`FeedViewQueryAdapter`, 페이지마다 `GROUP BY` 한 번) | 게시물과 댓글이 같은 feed 모듈. 틀어질 일이 없음 |
| 좋아요 · 북마크 수 | 미리 세어 저장 (반응 API가 갱신) | 이미 맞게 갱신됨 |

- 게시물 수는 삭제되지 않은 게시물 중 **나만 보기와 관리자 숨김을 뺀 것**을 셈 (#233). 셀지는 `Feed.countsInProfile()`. `V202612040033`이 기존 값을 한 번 맞춤
- 댓글 수는 삭제를 뺀 댓글과 답글(숨김 포함, 목록의 자리 수와 같게 #233). `feeds.comment_count` 컬럼은 쓰지 않음
- V27: `comments`에 `(feed_id, id)` · `(parent_id, id)` 인덱스 (그전에는 인덱스가 없어 전체를 훑었음)

### 2.6 프론트 연결 (`frontend/next.config.ts`의 `BACKEND_PATHS`)

`BACKEND_URL`을 정하면 아래 경로만 백엔드로, 나머지는 mock으로 감 (`USE_MOCK` 분기 없음)

| 경로 | 상태 |
| --- | --- |
| `/feeds`, `/feeds/:id`(지도 포함), `/feeds/:id/likes`, `/bookmarks`, `/users/:username/feeds`, `/media/:path*` | 🔄 #227 |
| `/feeds/:id/comments`, `/feeds/:id/comments/:path*` | 🔄 #227 |
| `/users/:username/places` (방문 지도) | ✅ 백엔드 (#360) |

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
| ✅ | #214 | **사진별 장소**: 장소 확인(404), `feed_photos.place_id` · `feed_places` FK(V38), 응답 사진별 장소 | 장소를 붙여도 저장이 안 됐음. GPS · 위치 버튼의 선행 |
| 1 | (프론트) | 작성 화면이 사진별 장소 공개 id를 `photos`로 보내기, "장소 저장은 준비 중" 안내 제거 | 백엔드 장소 검색 연결(#148) 필요 |
| ✅ | #231 | 게시물 응답 사진은 1시간 서명 주소. Supabase 전환과 함께 `FEED` 비공개, 채팅 게시물 카드는 `/feeds/{id}/cover`(302), 관리자 장소 사진은 `public-images`로 | 공개 → 비공개 전환 뒤에도 예전 주소가 열림 |
| ✅ | #200 | 게시물 경로 · 응답 id를 `public_id`(UUID)로 (#302) | 숫자 id 노출 · 순서 추측 |
| 4 | #233 | 후속 모음: 볼 수 없게 된 게시물의 내 댓글 · 반응 (숨김 댓글 표시 · 본문만 올리기 · 댓글 페이지네이션 · 나만 보기 글 수는 완료, HEIC 변환은 하지 않기로 함) | 다듬기 |
| 5 | (새 이슈) | 위치 버튼(현재 위치 → 주소) · 사진 EXIF GPS 장소 추천 | 좌표 → 주소 변환 API 결정 필요. 정해지면 #122도 풀림 |
| 6 | #179 3단계 | 저장 장소 출처 차단 조건, 프로필 차단 표시, 차단 프론트 | 차단 마무리 |
| ⏸ | #122 | 추천 탭 지역 필터 | 핀 · GPS 장소는 좌표만 있음 → 좌표 → 지역 변환이 먼저 (5장) |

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
| 12-01 | 프로필 게시물 수에서 나만 보기 글을 뺌 (내 프로필도 같은 수) | 다른 사람에게 비공개 글 수가 드러나지 않게, 인스타그램 보관함과 같은 방식 (#233) |
| 11-30 | 사진별 장소: `photos: [{ mediaFileId, placeId }]`, 연결할 수 없는 장소는 모두 404, 내 비공개 장소는 허용, 본문만 올리기는 후속 | 사진과 장소가 한 쌍이라 순서가 어긋나지 않음, 존재 숨김 (#214) |
| 11-30 | 차단은 양방향, 다시 차단하면 409, 차단 상대 댓글은 답글까지 숨김 | 인스타그램과 같은 방식 (#235 · #237) |
| 11-30 | 팔로우 · 차단은 두 회원 쌍 잠금(`pg_advisory_xact_lock`) | 동시 요청에서 차단과 팔로우가 함께 남는 것을 재현 · 확인 (#235) |
| 12-01 | **저장소를 Supabase Storage로 시작하고 나중에 AWS S3로 이전.** 버킷은 공개(`public-images`) · 게시물(`feed-images`) · 채팅(`dm-images`) 세 개, 게시물 · 채팅은 비공개 | R2 대신 Supabase를 먼저 씀. S3 호환 API라 이전은 설정값만 바꿈 |
| 11-29 | **R2 버킷은 피드 · DM 따로, 둘 다 비공개.** DM은 #230, 피드는 사진을 1시간 서명 주소로(#231) | 공개 버킷은 팔로워 공개 · 비공개 사진이 주소만으로 보이고, 공개 → 비공개 전환 뒤에도 예전 주소가 열림. 서명은 서버 계산만이라 0원, 다시 받는 읽기 요청도 무료 한도 안 |
| 12-04 | 숨긴 댓글은 자리를 남기고 남에게는 작성자까지 가림, 작성자의 수정은 막고 삭제만 허용(11-29 결정 대체), 댓글 수에 포함 | 대화 흐름 유지, 숨긴 내용을 바꿔 쓰지 못하게 (#233) |

---

## 5. 결정 대기

### 지역 필터 (#122): 지역을 어떤 형식으로 언제 저장할지

```
프론트가 보내는 값   "서울특별시 강남구 삼성동" (트리 경로, 여러 개면 쉼표)
places.region       채우는 코드 없음 → 전부 비어 있음 (#216 관리자 장소 등록도 채우지 않음)
mock 장소 지역      "성수동"처럼 동네 이름만 → mock에서도 지금 필터가 거의 안 걸림
```

정할 것: ① 저장 형식(전체 이름 경로 / 짧은 이름) ② 언제 채울지(장소 등록 시 주소에서 / 좌표 역지오코딩) ③ 필터 기준(`places.region` 앞부분 일치 / 주소 앞부분 일치)

**11-30 보류:** 핀 · GPS로 만든 커스텀 장소는 좌표만 저장하고 주소가 없어 주소 글자로 거를 수 없음. 장소를 만들 때 좌표 → 행정구역 변환으로 `places.region`을 채우는 방향 (#122 댓글). 위치 버튼 작업과 같은 변환 API를 씀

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
| #226 | 댓글 정렬 |
| #227 | 피드 · 댓글 프론트 연결 (#222 · #224 내용 포함), 프로필 필터 무한 스크롤 |
| #229 | 프로필 게시물 수 · 피드 댓글 수, comments 인덱스 |
| #235 · #237 | 회원 차단(V33), 차단 관계 404 · 목록 제외, 쌍 잠금 |
| #251 | 마이그레이션 테스트 수 고정 수정 (dev 빌드) |
| 🔄 #214 | 사진별 장소, V38 |
