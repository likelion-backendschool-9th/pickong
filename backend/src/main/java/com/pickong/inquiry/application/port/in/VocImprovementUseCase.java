package com.pickong.inquiry.application.port.in;

import com.pickong.inquiry.application.dto.VocImprovementView;
import com.pickong.inquiry.domain.vo.VocImprovementStatus;
import java.util.List;
import java.util.UUID;

public interface VocImprovementUseCase {
    List<VocImprovementView> list();
    UUID create(long adminId, String title);
    void update(long adminId, UUID id, VocImprovementStatus status);
    void link(long adminId, UUID inquiryId, UUID improvementId);
}
