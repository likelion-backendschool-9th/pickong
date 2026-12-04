-- 하루 방문 기록 (#428). 방문자 수, DAU, 재방문, 유입 출처의 원본. IP와 기기 정보는 저장하지 않습니다.
CREATE TABLE daily_visits (
    visit_date    DATE        NOT NULL,           -- 한국 시간 기준
    visitor_id    UUID        NOT NULL,           -- 브라우저가 만든 임의 값
    user_id       BIGINT      REFERENCES users (id) ON DELETE SET NULL, -- 비로그인은 NULL
    source        VARCHAR(100),                   -- utm_source 또는 들어온 사이트 주소의 호스트
    first_seen_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 하루에 브라우저와 회원의 조합마다 한 줄
CREATE UNIQUE INDEX uq_daily_visits_day_visitor_user ON daily_visits (visit_date, visitor_id, COALESCE(user_id, 0));
CREATE INDEX ix_daily_visits_user ON daily_visits (user_id, visit_date) WHERE user_id IS NOT NULL;
