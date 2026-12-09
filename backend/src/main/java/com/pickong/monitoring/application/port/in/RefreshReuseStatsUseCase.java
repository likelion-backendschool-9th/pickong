package com.pickong.monitoring.application.port.in;

import com.pickong.monitoring.application.dto.SystemStatus;
import java.time.Instant;

/**
 * Refresh Token 재사용 · 유예 재발급 일별 집계(#540). auth 이벤트를 받아 세고, 운영 상태 화면에 최근 7일을 보여 줍니다.
 * 통계용이라 서버가 멈추면 몇 건 빠질 수 있습니다.
 */
public interface RefreshReuseStatsUseCase {

    /**
     * 한 건을 셉니다. 날짜는 한국 시간 기준입니다.
     *
     * @param outcome             {@code GRACE_RETRY}(유예 재발급) · {@code REVOKED}(세션 폐기)
     * @param reason              원인 이름 (auth 이벤트의 Reason)
     * @param sinceRevokedSeconds 폐기 후 다시 오기까지 걸린 초
     */
    void record(String outcome, String reason, long sinceRevokedSeconds, Instant occurredAt);

    /** 오늘을 포함한 최근 7일(한국 시간) 합계 */
    SystemStatus.RefreshReuse lastWeek(Instant now);

    /** 보관 기간(기본 90일)이 지난 날의 행을 지웁니다. 지운 행 수 */
    int deleteExpired();
}
