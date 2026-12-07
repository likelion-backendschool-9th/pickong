package com.pickong.creator.application.dto;

import com.pickong.creator.domain.vo.CreatorStatus;
import java.math.BigDecimal;
import java.util.List;

public record MyCreatorStatus(String status, CreatorStatus qualificationStatus, CreatorApplicationView application,
        List<CreatorApplicationView> history, BigDecimal feeRate) {

    public static MyCreatorStatus from(CreatorStatus qualification, List<CreatorApplicationView> history,
            BigDecimal feeRate) {
        CreatorApplicationView latest = history.isEmpty() ? null : history.getFirst();
        String status = qualification != null ? qualification.name()
                : latest == null ? "NONE" : latest.status().name();
        return new MyCreatorStatus(status, qualification, latest, List.copyOf(history), feeRate);
    }
}
