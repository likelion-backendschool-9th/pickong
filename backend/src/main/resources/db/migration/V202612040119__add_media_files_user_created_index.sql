-- 업로드 주소 발급 횟수 제한(#354): 회원별 최근 발급 수를 세는 인덱스
CREATE INDEX ix_media_files_user_created ON media_files (user_id, created_at);
