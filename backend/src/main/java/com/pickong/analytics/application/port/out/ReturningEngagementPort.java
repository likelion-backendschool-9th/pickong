package com.pickong.analytics.application.port.out;

import com.pickong.analytics.application.dto.ReturningEngagementReport;
import java.time.LocalDate;

public interface ReturningEngagementPort {
    ReturningEngagementReport fetch(LocalDate from, LocalDate to);
}
