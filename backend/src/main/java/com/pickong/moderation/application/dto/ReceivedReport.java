package com.pickong.moderation.application.dto;

import com.pickong.moderation.domain.vo.ReportTargetType;
import java.time.OffsetDateTime;

/** 회원에게 들어온 신고. 신고자 id는 담지 않습니다. */
public record ReceivedReport(
        long id,
        ReportTargetType targetType,
        String reason,
        String detail,
        String status,
        OffsetDateTime createdAt) {
}
