package com.pickong.analytics.application.port.in;

import com.pickong.analytics.application.dto.ServiceStats;

public interface ServiceStatsQueryUseCase {

    ServiceStats getStats();
}
