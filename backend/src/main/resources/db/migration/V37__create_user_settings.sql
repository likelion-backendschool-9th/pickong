-- 푸시 알림 설정 (#100). 회원마다 한 줄이고, 설정을 처음 저장할 때 만듦 (없으면 기본값: 모두 켬)
-- 푸시를 실제로 보내는 기능(디바이스 등록)은 보류라 지금은 값만 저장하고, 나중에 알림 · 푸시 기능이 읽음
-- 마케팅 수신은 여기에 두지 않음: 약관 동의 기록(user_terms_agreements의 MARKETING)이 하나뿐인 기준
-- V35는 #254(장소 카테고리 · 핀 색), V36은 #261(채팅 게시물 첨부)이 써서 V37을 씀
CREATE TABLE user_settings (
    user_id                      BIGINT      PRIMARY KEY,
    -- 끄면 아래 항목과 상관없이 푸시를 보내지 않음
    push_enabled                 BOOLEAN     NOT NULL DEFAULT TRUE,
    notification_feed_like       BOOLEAN     NOT NULL DEFAULT TRUE,
    notification_comment         BOOLEAN     NOT NULL DEFAULT TRUE,
    notification_follow          BOOLEAN     NOT NULL DEFAULT TRUE,
    notification_message         BOOLEAN     NOT NULL DEFAULT TRUE,
    notification_plan_reminder   BOOLEAN     NOT NULL DEFAULT TRUE,
    updated_at                   TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- 회원 행은 탈퇴해도 익명화만 하고 지우지 않음. 지울 일이 생기면 설정도 같이 지움
    CONSTRAINT fk_user_settings_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
