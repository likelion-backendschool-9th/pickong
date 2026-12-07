-- #502 리뷰: 비밀번호를 초기화하면 그 관리자의 기존 세션을 끊습니다.
-- 로그인할 때 이 값을 세션에 담고, 매 요청 DB 값과 다르면 세션을 무효로 봅니다.
ALTER TABLE admins ADD COLUMN session_version INT NOT NULL DEFAULT 0;
