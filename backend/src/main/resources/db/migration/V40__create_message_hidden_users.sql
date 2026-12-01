-- 회원에게 숨긴 메시지 (#256)
-- 보낼 때 보낸 사람과 차단 사이(누가 차단했든)인 참여자에게는 그 메시지를 숨깁니다. 1:1(나를 차단한 상대에게 보낸 메시지)과
-- 그룹(차단 사이인 사람끼리) 모두 같습니다. 보낼 때 남겨 두므로 차단을 풀어도 계속 숨깁니다.
-- V39는 #270(게시물 수 다시 세기)이 써서 V40을 씀
CREATE TABLE message_hidden_users (
    message_id BIGINT NOT NULL REFERENCES messages (id) ON DELETE CASCADE,
    user_id    BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    PRIMARY KEY (message_id, user_id)
);

-- 회원 탈퇴 등으로 회원 행을 지울 때 CASCADE가 쓰는 인덱스
CREATE INDEX ix_message_hidden_users_user_id ON message_hidden_users (user_id);
