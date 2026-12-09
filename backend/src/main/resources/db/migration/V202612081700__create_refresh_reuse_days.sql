-- Refresh Token 재사용 · 유예 재발급 일별 집계 (monitoring 모듈, #540)
-- auth가 재사용을 감지하거나 유예로 재발급하면 커밋 후 이벤트로 받아 (날짜, 결과, 원인, 경과 구간)별로 셉니다.
-- 회원 id · 토큰은 저장하지 않습니다. 날짜는 한국 시간, 90일이 지난 행은 매일 정리 작업이 지웁니다.
CREATE TABLE refresh_reuse_days (
    usage_date     DATE        NOT NULL,
    outcome        VARCHAR(20) NOT NULL, -- GRACE_RETRY(유예 재발급) · REVOKED(세션 폐기)
    reason         VARCHAR(20) NOT NULL, -- WITHIN_GRACE · GRACE_EXPIRED · SESSION_ENDED · CONCURRENT
    elapsed_bucket VARCHAR(20) NOT NULL, -- 폐기 후 다시 오기까지: UNDER_30S · UNDER_5M · UNDER_1H · UNDER_1D · OVER_1D
    count          INTEGER     NOT NULL DEFAULT 0,
    PRIMARY KEY (usage_date, outcome, reason, elapsed_bucket),
    CONSTRAINT ck_refresh_reuse_days_count CHECK (count >= 0)
);
