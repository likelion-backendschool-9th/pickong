-- 저장한 동선의 실제 도보 구간(#418). 순서를 저장할 때 이어지는 항목 쌍 중 카카오 도보 경로로 받은 것만 남깁니다.
-- 카카오 운영정책(사용자 경험 개선 목적의 캐시만, 최신으로 유지)에 따라 7일 뒤 만료되고, 만료된 구간은 읽지 않으며 다음 저장 때 지웁니다.
-- 걷는 시간은 오가는 방향이 같다고 보고 쌍을 작은 항목 id → 큰 항목 id 방향으로 한 번만 둡니다(path도 그 방향).
CREATE TABLE plan_route_legs (
    plan_id      BIGINT      NOT NULL,
    from_item_id BIGINT      NOT NULL,
    to_item_id   BIGINT      NOT NULL,
    minutes      INT         NOT NULL CHECK (minutes >= 0),
    meters       INT         NOT NULL CHECK (meters >= 0),
    -- [[위도, 경도], ...] 출발 → 도착
    path         JSONB       NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_plan_route_legs PRIMARY KEY (plan_id, from_item_id, to_item_id),
    CONSTRAINT ck_plan_route_legs_order CHECK (from_item_id < to_item_id),
    CONSTRAINT fk_plan_route_legs_plan FOREIGN KEY (plan_id) REFERENCES plans (id) ON DELETE CASCADE,
    CONSTRAINT fk_plan_route_legs_from FOREIGN KEY (from_item_id) REFERENCES plan_items (id) ON DELETE CASCADE,
    CONSTRAINT fk_plan_route_legs_to FOREIGN KEY (to_item_id) REFERENCES plan_items (id) ON DELETE CASCADE
);
