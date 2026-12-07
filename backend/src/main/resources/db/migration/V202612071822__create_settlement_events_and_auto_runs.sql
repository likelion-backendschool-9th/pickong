CREATE TABLE settlement_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    settlement_id BIGINT NOT NULL REFERENCES creator_settlements(id) ON DELETE RESTRICT,
    admin_id BIGINT REFERENCES admins(id) ON DELETE RESTRICT,
    action VARCHAR(30) NOT NULL CHECK (action IN ('CLOSE', 'HOLD', 'RELEASE', 'EXTERNAL_CANCELLATION')),
    from_status VARCHAR(20) CHECK (from_status IN ('PENDING', 'CONFIRMED', 'HELD', 'PAID')),
    to_status VARCHAR(20) NOT NULL CHECK (to_status IN ('PENDING', 'CONFIRMED', 'HELD', 'PAID')),
    reason TEXT,
    occurred_at TIMESTAMPTZ NOT NULL,
    CHECK ((from_status IS NULL) = (action = 'CLOSE')),
    CHECK (action NOT IN ('HOLD', 'RELEASE') OR admin_id IS NOT NULL),
    CHECK (action <> 'HOLD' OR (reason IS NOT NULL AND char_length(btrim(reason)) BETWEEN 2 AND 200))
);
CREATE INDEX ix_settlement_events_history ON settlement_events(settlement_id, occurred_at, id);
CREATE UNIQUE INDEX ux_settlement_events_close ON settlement_events(settlement_id) WHERE action = 'CLOSE';

CREATE TABLE settlement_auto_runs (
    period DATE PRIMARY KEY CHECK (extract(day FROM period) = 1),
    completed_at TIMESTAMPTZ NOT NULL
);
