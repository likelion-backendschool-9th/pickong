-- comments에 인덱스가 없어 댓글 목록 · 답글 · 댓글 수 조회가 테이블 전체를 훑었음 (#184)
-- PostgreSQL은 외래 키에 인덱스를 자동으로 만들지 않음

-- 게시물의 최상위 댓글 목록(정렬 · 커서는 id)과 피드 응답의 댓글 수 (WHERE feed_id = ? ... ORDER BY id)
CREATE INDEX ix_comments_feed_id ON comments (feed_id, id);

-- 답글 목록과 '살아 있는 답글이 있는지' 확인 (WHERE parent_id = ? ... ORDER BY id)
CREATE INDEX ix_comments_parent_id ON comments (parent_id, id);
