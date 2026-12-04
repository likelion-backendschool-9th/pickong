-- 이미 익명화된 회원의 게시물 사진 연결 끊기 (#103)
-- 연결이 끊긴 사진의 기록과 저장소 파일은 게시물 사진 정리 작업(#171)이 지움. 처리 대기 신고의 증거 사진은 그 작업이 남김 (#362)
DELETE FROM feed_photos fp
 USING feeds f, users u
 WHERE f.id = fp.feed_id
   AND u.id = f.user_id
   AND u.status = 'WITHDRAWN';
