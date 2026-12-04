-- 피드, 팔로우 정리가 들어오기 전에 익명화된 회원 보정 (#103)
-- 1. 게시물 소프트 삭제와 게시물 수
UPDATE feeds f
   SET deleted_at = now(), updated_at = now()
  FROM users u
 WHERE u.id = f.user_id
   AND u.status = 'WITHDRAWN'
   AND f.deleted_at IS NULL;

UPDATE users
   SET feed_count = 0
 WHERE status = 'WITHDRAWN'
   AND feed_count <> 0;

-- 2. 팔로우를 지우고, 지운 만큼 양쪽의 팔로잉, 팔로워 수를 줄임
WITH gone AS (
    DELETE FROM follows
     WHERE follower_id IN (SELECT id FROM users WHERE status = 'WITHDRAWN')
        OR followee_id IN (SELECT id FROM users WHERE status = 'WITHDRAWN')
 RETURNING follower_id, followee_id
), deltas AS (
    SELECT user_id, sum(following) AS following, sum(follower) AS follower
      FROM (SELECT follower_id AS user_id, 1 AS following, 0 AS follower FROM gone
            UNION ALL
            SELECT followee_id, 0, 1 FROM gone) x
     GROUP BY user_id
)
UPDATE users u
   SET following_count = greatest(u.following_count - d.following, 0),
       follower_count = greatest(u.follower_count - d.follower, 0)
  FROM deltas d
 WHERE u.id = d.user_id;
