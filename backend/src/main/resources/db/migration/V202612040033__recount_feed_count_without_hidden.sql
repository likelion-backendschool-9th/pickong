-- 프로필 게시물 수(users.feed_count)에서 관리자가 숨긴 게시물을 뺍니다 (#233).
-- 세는 게시물: 나만 보기 아님 · 숨김 아님 · 삭제 아님. 값이 다른 회원만 고칩니다.
UPDATE users u
   SET feed_count = c.cnt
  FROM (SELECT m.id, count(f.id) AS cnt
          FROM users m
          LEFT JOIN feeds f
            ON f.user_id = m.id
           AND f.visibility <> 'PRIVATE'
           AND f.hidden_at IS NULL
           AND f.deleted_at IS NULL
         GROUP BY m.id) c
 WHERE u.id = c.id
   AND u.feed_count <> c.cnt;
