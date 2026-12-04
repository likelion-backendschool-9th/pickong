-- 내 북마크 목록 (#420): 회원별 최신순으로 읽음. 기존 UNIQUE (feed_id, user_id)는 user_id 조회에 못 씀
CREATE INDEX ix_feed_bookmarks_user_created ON feed_bookmarks (user_id, created_at DESC);
