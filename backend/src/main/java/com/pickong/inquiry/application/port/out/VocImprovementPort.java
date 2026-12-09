package com.pickong.inquiry.application.port.out;

import com.pickong.inquiry.domain.VocImprovement;
import com.pickong.inquiry.domain.vo.VocImprovementStatus;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface VocImprovementPort {
    VocImprovement create(long adminId, String title, OffsetDateTime now);
    Optional<VocImprovement> lock(UUID publicId);
    void update(long id, VocImprovementStatus status, OffsetDateTime releasedAt, OffsetDateTime now);
}
