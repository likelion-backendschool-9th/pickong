-- 일정 알림 (#479, common 5.16 · 5.21)

-- ── user_settings: 일정 알림 시각 ─────────────────────────
-- 방문할 날의 전날(DAY_BEFORE) · 당일(SAME_DAY)과 정각(한국 시간 6~23시). 기본은 전날 20시입니다.
-- 켜고 끄기(notification_plan_reminder)는 다른 알림처럼 푸시에만 적용하고, 시각은 알림 목록에 저장하는 때도 정합니다.
ALTER TABLE user_settings
    ADD COLUMN plan_reminder_day  VARCHAR(10) DEFAULT 'DAY_BEFORE' NOT NULL,
    ADD COLUMN plan_reminder_hour SMALLINT    DEFAULT 20           NOT NULL,
    ADD CONSTRAINT ck_user_settings_plan_reminder_day CHECK (plan_reminder_day IN ('DAY_BEFORE', 'SAME_DAY')),
    ADD CONSTRAINT ck_user_settings_plan_reminder_hour CHECK (plan_reminder_hour BETWEEN 6 AND 23);

-- ── notifications: PLAN_REMINDER ─────────────────────────
-- 한 사람(actor_id)이 없는 첫 알림입니다. 대상은 일정(plans.id, FK 없음)이고, 일정 하나에 한 번만 남깁니다.
ALTER TABLE notifications
    DROP CONSTRAINT ck_notifications_type,
    DROP CONSTRAINT ck_notifications_target;
ALTER TABLE notifications
    ADD CONSTRAINT ck_notifications_type CHECK (type IN ('FOLLOW', 'FEED_LIKE', 'COMMENT', 'COMMENT_REPLY', 'COMMENT_LIKE', 'PLAN_REMINDER')),
    ADD CONSTRAINT ck_notifications_target CHECK (((target_type IS NULL) AND (target_id IS NULL)) OR ((target_type IN ('FEED', 'COMMENT', 'PLAN')) AND (target_id IS NOT NULL))),
    -- 일정 알림만 한 사람이 없고, 다른 알림은 반드시 있음
    ADD CONSTRAINT ck_notifications_actor CHECK ((type = 'PLAN_REMINDER') = (actor_id IS NULL));

-- 팔로우 · 좋아요에 더해 일정 알림도 일정 하나에 하나만 (스케줄러가 여러 번 돌거나 알림 시각을 바꿔도).
-- 한 사람이 NULL이라 NULLS NOT DISTINCT로 같은 값처럼 비교합니다
DROP INDEX ux_notifications_once;
CREATE UNIQUE INDEX ux_notifications_once ON notifications (user_id, type, actor_id, target_type, target_id) NULLS NOT DISTINCT
    WHERE type IN ('FOLLOW', 'FEED_LIKE', 'COMMENT_LIKE', 'PLAN_REMINDER');

-- ── plans: 일정 알림 대상 찾기 ────────────────────────────
-- 매시 정각에 회원과 상관없이 오늘 · 내일 날짜의 다녀오지 않은 일정을 찾습니다 (PlanReminderQueryAdapter)
CREATE INDEX ix_plans_date_not_done ON plans (plan_date) WHERE status <> 'DONE';
