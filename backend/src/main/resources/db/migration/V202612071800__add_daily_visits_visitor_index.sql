-- 가입 출처가 visitor_id로 같은 브라우저의 비로그인 행을 찾음 (#472)
CREATE INDEX ix_daily_visits_visitor ON daily_visits (visitor_id, visit_date);
