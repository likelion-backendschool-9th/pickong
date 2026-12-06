package com.pickong.analytics.application.port.out;

import java.time.LocalDate;
import java.util.UUID;

public interface VisitPort {

    void insertIfAbsent(LocalDate date, UUID visitorId, Long userId, String source);

    void anonymize(long userId);

    int deleteBefore(LocalDate date);
}
