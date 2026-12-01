-- 게시물 목록을 숫자 id 대신 (작성 시각, 공개 id) 순서로 읽기 위한 인덱스 (#200)
-- 목록 cursor에 숫자 id를 쓰면 번호 차이로 볼 수 없는 글(비공개 · 남의 글)의 개수와 전체 게시물 수가 드러나서 바꿈
-- 세 목록(추천 · 팔로잉 · 프로필)은 모두 삭제 · 숨김 글을 빼므로, 그 조건을 건 부분 인덱스로 크기를 줄임

-- 추천 탭: 전체 글을 최신순으로 훑으며 공개 글만 고름
CREATE INDEX idx_feeds_list_created ON feeds (created_at DESC, public_id DESC)
    WHERE deleted_at IS NULL AND hidden_at IS NULL;

-- 프로필 탭 · 팔로잉 탭: 회원별로 최신순 (이전에는 user_id 인덱스가 없어 전체 글을 훑었음)
CREATE INDEX idx_feeds_list_user_created ON feeds (user_id, created_at DESC, public_id DESC)
    WHERE deleted_at IS NULL AND hidden_at IS NULL;

-- 작성 시각 기본값을 트랜잭션 시작 시각(now) → 실제로 넣는 순간(clock_timestamp)으로
-- 이제 목록 순서가 작성 시각이라, 한 트랜잭션에서 SQL로 여러 글을 넣으면(테스트 · 수동 데이터) 시각이 모두 같아져 순서가 무작위가 됨
-- 앱은 작성 시각을 직접 넣어서 이 기본값을 쓰지 않음
ALTER TABLE feeds ALTER COLUMN created_at SET DEFAULT clock_timestamp();
