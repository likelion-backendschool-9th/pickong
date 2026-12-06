package com.pickong.analytics.application.port.out;

import com.pickong.analytics.application.dto.UsageTrend;
import java.time.LocalDate;
import java.util.List;

public interface UsageTrendQueryPort {

    /** from부터 to까지 빈 날 없이 날짜순 */
    List<UsageTrend.Day> daily(LocalDate from, LocalDate to);

    UsageTrend.Activation activation(LocalDate from);

    UsageTrend.Waiting waiting();

    UsageTrend.Ai ai(LocalDate previousFrom, LocalDate from);
}
