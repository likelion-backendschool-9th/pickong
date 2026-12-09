package com.pickong.inquiry.application.port.out;

import com.pickong.inquiry.application.dto.InquiryView;
import com.pickong.inquiry.domain.vo.InquiryType;
import com.pickong.inquiry.domain.vo.InquiryIssueKind;
import com.pickong.inquiry.domain.vo.InquiryRootCause;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/** 문의 저장소 */
public interface InquiryPersistencePort {

    /** 접수 중 상태로 저장하고 공개 id를 돌려줌 */
    UUID insert(long userId, InquiryType type, String content);

    Optional<InquiryView> findOwned(long userId, UUID inquiryId);

    /** 최신순. offset부터 limit건 */
    List<InquiryView> findOwnedPage(long userId, int offset, int limit);

    /** 접수 중일 때만 취소. 바뀐 행이 있으면 true */
    boolean cancel(long userId, UUID inquiryId);

    /** 접수 중일 때만 처리 완료로 바꿈. 바뀌면 내부 id를 돌려주고 아니면 비어 있음 */
    OptionalLong resolve(long adminId, UUID inquiryId, OffsetDateTime now);

    /** 문의가 있으면 분류를 저장하고 내부 id를 돌려줌 */
    OptionalLong classify(long adminId, UUID inquiryId, InquiryIssueKind issueKind, InquiryRootCause rootCause,
            OffsetDateTime now);

    OptionalLong linkImprovement(UUID inquiryId, Long improvementId);

    /** 회원의 모든 문의 내용을 바꿈. 이미 같은 내용이면 건드리지 않음 */
    void replaceContent(long userId, String content);
}
