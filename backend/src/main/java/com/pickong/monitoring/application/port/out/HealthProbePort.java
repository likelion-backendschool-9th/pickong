package com.pickong.monitoring.application.port.out;

import com.pickong.monitoring.application.dto.ComponentStatus;
import java.util.List;

public interface HealthProbePort {

    List<ComponentStatus> probe();

    /** 최근 24시간 AI 장소 추출 [전체, 실패] */
    long[] importRunsLast24h();
}
