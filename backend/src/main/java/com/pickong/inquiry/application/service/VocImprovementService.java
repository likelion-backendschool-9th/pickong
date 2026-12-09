package com.pickong.inquiry.application.service;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.inquiry.application.dto.VocImprovementView;
import com.pickong.inquiry.application.port.in.VocImprovementUseCase;
import com.pickong.inquiry.application.port.out.VocImprovementPort;
import com.pickong.inquiry.application.port.out.VocImprovementQueryPort;
import com.pickong.inquiry.application.port.out.InquiryPersistencePort;
import com.pickong.inquiry.domain.InquiryErrorCode;
import com.pickong.inquiry.domain.vo.VocImprovementStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VocImprovementService implements VocImprovementUseCase {
    private final VocImprovementPort tasks;
    private final VocImprovementQueryPort query;
    private final InquiryPersistencePort inquiries;
    private final AdminActionLogUseCase audit;
    private final Clock clock;
    public VocImprovementService(VocImprovementPort tasks, VocImprovementQueryPort query,
            InquiryPersistencePort inquiries, AdminActionLogUseCase audit, Clock clock) {
        this.tasks = tasks; this.query = query; this.inquiries = inquiries; this.audit = audit; this.clock = clock;
    }
    @Override
    public List<VocImprovementView> list() { return query.list(); }
    @Override
    @Transactional
    public UUID create(long adminId, String rawTitle) {
        String title = rawTitle == null ? "" : rawTitle.strip();
        if (title.isBlank() || title.codePointCount(0, title.length()) > 160)
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        OffsetDateTime now = OffsetDateTime.now(clock);
        var task = tasks.create(adminId, title, now);
        audit.record(new AdminActionLogEntry(adminId, "CREATE_VOC_IMPROVEMENT", "VOC_IMPROVEMENT", task.id(), null, null, null, now));
        return task.publicId();
    }
    @Override
    @Transactional
    public void update(long adminId, UUID id, VocImprovementStatus status) {
        if (status == null) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        var task = tasks.lock(id).orElseThrow(() -> new BusinessException(InquiryErrorCode.VOC_IMPROVEMENT_NOT_FOUND));
        if (task.status() == status) return;
        OffsetDateTime now = OffsetDateTime.now(clock);
        tasks.update(task.id(), status, status == VocImprovementStatus.RELEASED ? now : null, now);
        audit.record(new AdminActionLogEntry(adminId, "UPDATE_VOC_IMPROVEMENT", "VOC_IMPROVEMENT", task.id(), null, status.name(), null, now));
    }
    @Override
    @Transactional
    public void link(long adminId, UUID inquiryId, UUID improvementId) {
        Long taskId = improvementId == null ? null : tasks.lock(improvementId)
                .orElseThrow(() -> new BusinessException(InquiryErrorCode.VOC_IMPROVEMENT_NOT_FOUND)).id();
        long inquiry = inquiries.linkImprovement(inquiryId, taskId)
                .orElseThrow(() -> new BusinessException(InquiryErrorCode.INQUIRY_NOT_FOUND));
        audit.record(new AdminActionLogEntry(adminId, "LINK_VOC_IMPROVEMENT", "INQUIRY", inquiry,
                null, improvementId == null ? "연결 해제" : improvementId.toString(), null, OffsetDateTime.now(clock)));
    }
}
