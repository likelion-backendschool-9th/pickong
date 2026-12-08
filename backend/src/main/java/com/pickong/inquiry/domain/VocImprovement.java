package com.pickong.inquiry.domain;

import com.pickong.inquiry.domain.vo.VocImprovementStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record VocImprovement(long id, UUID publicId, VocImprovementStatus status, OffsetDateTime releasedAt) {}
