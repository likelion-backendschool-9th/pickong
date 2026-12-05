-- 감사 기록 화면의 최신순 조회용
CREATE INDEX ix_admin_action_logs_created_at ON admin_action_logs (created_at DESC, id DESC);
