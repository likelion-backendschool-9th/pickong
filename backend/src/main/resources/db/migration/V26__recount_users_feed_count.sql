-- users.feed_count(프로필 "게시물 N")를 실제 게시물 수로 한 번 맞춤 (#184)
-- 그동안 게시물 작성 · 삭제 때 아무도 갱신하지 않아 0으로 남아 있었음. 이후로는 feed 모듈이 작성 +1 · 본인 삭제 -1을 요청함
-- 셀 대상: 삭제(deleted_at)되지 않은 본인 게시물 전부. 공개 범위 · 관리자 숨김과 상관없이 셈
UPDATE users u
SET feed_count = (SELECT count(*) FROM feeds f WHERE f.user_id = u.id AND f.deleted_at IS NULL)
WHERE u.feed_count IS DISTINCT FROM (SELECT count(*) FROM feeds f WHERE f.user_id = u.id AND f.deleted_at IS NULL);
