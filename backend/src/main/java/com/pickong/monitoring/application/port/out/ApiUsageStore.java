package com.pickong.monitoring.application.port.out;

import com.pickong.monitoring.application.dto.ApiUsageView.Alert;
import com.pickong.monitoring.application.dto.ApiUsageView.Day;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface ApiUsageStore {
    record Policy(String apiId, String name, String purpose, Integer monthlyLimit, boolean blockOnLimit) {}
    record Counts(int calls, int failures) {}

    record PendingAlert(String apiId, String month, int threshold, int calls, int limit, String name) {}

    List<Policy> policies();

    /** 정책 변경과 호출 예약이 동일한 행을 먼저 잠급니다. */
    Optional<Policy> lockPolicy(String apiId);

    void updatePolicy(Policy policy, OffsetDateTime now);

    Counts monthlyCounts(String apiId, String month);

    List<Day> dailyCounts(String apiId, LocalDate through);

    List<Alert> sentAlerts(String apiId, String month);

    void enqueueAlerts(Policy policy, String month, int calls, OffsetDateTime now);

    int addAttempt(String apiId, String month, LocalDate date, OffsetDateTime now);

    void addFailure(String apiId, String month, OffsetDateTime now);

    Optional<PendingAlert> lockNextAlert(OffsetDateTime now);

    void markSent(PendingAlert alert, OffsetDateTime sentAt);

    void defer(PendingAlert alert, OffsetDateTime nextAttemptAt);
}
