-- 일정 날짜 바꾸기 (#495, common 5.19 · 5.16)
-- 날짜를 마지막으로 바꾼 시각입니다. 바꾼 적이 없으면 NULL이고 만든 시각(created_at)을 씁니다.
-- 일정 알림은 '알릴 시각 전에 이 날짜로 정해진 일정'만 보냅니다(PlanReminderQueryAdapter). 저녁에 날짜를 내일로 옮기자마자
-- 알림이 오지 않게 하려는 것으로, 만든 시각과 같은 규칙입니다.
ALTER TABLE plans ADD COLUMN date_changed_at TIMESTAMPTZ;
