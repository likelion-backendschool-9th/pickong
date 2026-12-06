package com.pickong.analytics.application.port.out;

import com.pickong.analytics.application.dto.ServiceStats;
import java.time.LocalDate;

public interface ServiceStatsQueryPort {

    ServiceStats find(LocalDate from, LocalDate today);
}
