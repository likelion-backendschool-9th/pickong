package com.pickong.inquiry.application.dto;

import com.pickong.inquiry.domain.vo.VocImprovementStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record VocImprovementView(UUID id, String title, VocImprovementStatus status, OffsetDateTime releasedAt,
        long linkedInquiries) {}
