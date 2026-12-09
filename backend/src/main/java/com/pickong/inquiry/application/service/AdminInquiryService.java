package com.pickong.inquiry.application.service;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.inquiry.application.dto.AdminInquiryView;
import com.pickong.inquiry.application.port.in.AdminInquiryUseCase;
import com.pickong.inquiry.application.port.out.AdminInquiryQueryPort;
import com.pickong.inquiry.application.port.out.InquiryPersistencePort;
import com.pickong.inquiry.domain.InquiryErrorCode;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryIssueKind;
import com.pickong.inquiry.domain.vo.InquiryRootCause;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminInquiryService implements AdminInquiryUseCase {

    static final int LIST_LIMIT = 100;
    static final String RESOLVE_ACTION = "RESOLVE_INQUIRY";
    static final String CLASSIFY_ACTION = "CLASSIFY_INQUIRY";

    private final AdminInquiryQueryPort query;
    private final InquiryPersistencePort inquiries;
    private final AdminActionLogUseCase audit;
    private final Clock clock;

    public AdminInquiryService(AdminInquiryQueryPort query, InquiryPersistencePort inquiries,
            AdminActionLogUseCase audit, Clock clock) {
        this.query = query;
        this.inquiries = inquiries;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public List<AdminInquiryView> list(InquiryStatus status) {
        return query.recent(status, LIST_LIMIT);
    }

    @Override
    @Transactional
    public void resolve(long adminId, UUID inquiryId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        long id = inquiries.resolve(adminId, inquiryId, now)
                .orElseThrow(() -> new BusinessException(InquiryErrorCode.INQUIRY_NOT_RESOLVABLE));
        // 처리 완료와 작업 기록은 같은 트랜잭션
        audit.record(new AdminActionLogEntry(adminId, RESOLVE_ACTION, "INQUIRY", id, null, null, null, now));
    }

    @Override
    @Transactional
    public void classify(long adminId, UUID inquiryId, InquiryIssueKind issueKind, InquiryRootCause rootCause) {
        if (issueKind == null || rootCause == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        long id = inquiries.classify(adminId, inquiryId, issueKind, rootCause, now)
                .orElseThrow(() -> new BusinessException(InquiryErrorCode.INQUIRY_NOT_FOUND));
        audit.record(new AdminActionLogEntry(adminId, CLASSIFY_ACTION, "INQUIRY", id, null,
                issueKind.name() + ":" + rootCause.name(), null, now));
    }

}
