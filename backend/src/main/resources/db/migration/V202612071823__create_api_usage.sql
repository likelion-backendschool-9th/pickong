-- 관리 대상 외부 API의 월간 호출 횟수. 금액이 아니라 한국 시간 기준 호출 시도 횟수입니다.
-- 막히기 전에 올린 횟수만 남기고, 한 달·한 API 집계는 한 행입니다.
CREATE TABLE api_usage_policies (
    api_id          VARCHAR(40) PRIMARY KEY,
    display_name    VARCHAR(40) NOT NULL,
    purpose         VARCHAR(80) NOT NULL,
    monthly_limit   INTEGER,
    block_on_limit  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_api_usage_policies_name CHECK (btrim(display_name) <> ''),
    CONSTRAINT ck_api_usage_policies_purpose CHECK (btrim(purpose) <> ''),
    CONSTRAINT ck_api_usage_policies_limit CHECK (monthly_limit IS NULL OR (monthly_limit >= 1 AND monthly_limit <= 10000000)),
    CONSTRAINT ck_api_usage_policies_block CHECK (block_on_limit = FALSE OR monthly_limit IS NOT NULL)
);

CREATE TABLE api_usage_months (
    api_id            VARCHAR(40) NOT NULL,
    year_month        CHAR(7) NOT NULL,
    call_count        INTEGER NOT NULL DEFAULT 0,
    failed_count      INTEGER NOT NULL DEFAULT 0,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (api_id, year_month),
    CONSTRAINT fk_api_usage_months_policy FOREIGN KEY (api_id) REFERENCES api_usage_policies (api_id) ON DELETE RESTRICT,
    CONSTRAINT ck_api_usage_months_key CHECK (year_month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT ck_api_usage_months_counts CHECK (call_count >= 0 AND failed_count BETWEEN 0 AND call_count)
);

CREATE TABLE api_usage_days (
    api_id      VARCHAR(40) NOT NULL,
    usage_date  DATE NOT NULL,
    call_count  INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (api_id, usage_date),
    CONSTRAINT fk_api_usage_days_policy FOREIGN KEY (api_id) REFERENCES api_usage_policies (api_id) ON DELETE RESTRICT,
    CONSTRAINT ck_api_usage_days_count CHECK (call_count >= 0)
);

-- 호출 코드와 관리자 화면 계약에 있는 대상만 등록합니다. 한도와 차단은 비어 있는 상태가 기본입니다.
INSERT INTO api_usage_policies (api_id, display_name, purpose)
VALUES
    ('gemini', 'Gemini', 'AI 장소 추출'),
    ('kakao-walk', '카카오 도보 경로', '일정 이동 경로');

CREATE TABLE api_usage_alerts (
    api_id           VARCHAR(40) NOT NULL,
    year_month       CHAR(7) NOT NULL,
    threshold        INTEGER NOT NULL CHECK (threshold IN (80, 100)),
    call_count       INTEGER NOT NULL CHECK (call_count > 0),
    monthly_limit    INTEGER NOT NULL CHECK (monthly_limit BETWEEN 1 AND 10000000),
    next_attempt_at  TIMESTAMPTZ NOT NULL,
    sent_at          TIMESTAMPTZ,
    PRIMARY KEY (api_id, year_month, threshold),
    FOREIGN KEY (api_id, year_month) REFERENCES api_usage_months (api_id, year_month) ON DELETE RESTRICT
);

CREATE INDEX ix_api_usage_alerts_pending ON api_usage_alerts (next_attempt_at) WHERE sent_at IS NULL;
