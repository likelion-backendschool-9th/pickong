-- 프로필 "게시물 N"(users.feed_count)에서 나만 보기(PRIVATE) 게시물을 뺌 (#233)
-- 다른 사람이 프로필을 볼 때 비공개 글이 몇 개인지 드러나지 않게. 이후로는 feed 모듈이 작성 · 삭제 · 공개 범위 변경 때 맞춤
-- 셀 대상: 삭제(deleted_at)되지 않았고 나만 보기가 아닌 본인 게시물 (전체 공개 · 팔로워 공개). 관리자 숨김은 지금처럼 셈(추후 논의)
UPDATE users u
SET feed_count = (SELECT count(*) FROM feeds f
                  WHERE f.user_id = u.id AND f.deleted_at IS NULL AND f.visibility <> 'PRIVATE')
WHERE u.feed_count IS DISTINCT FROM (SELECT count(*) FROM feeds f
                                     WHERE f.user_id = u.id AND f.deleted_at IS NULL AND f.visibility <> 'PRIVATE');
