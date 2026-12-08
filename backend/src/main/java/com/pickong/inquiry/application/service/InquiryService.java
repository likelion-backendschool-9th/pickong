package com.pickong.inquiry.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.inquiry.application.dto.InquiryPage;
import com.pickong.inquiry.application.dto.InquiryView;
import com.pickong.inquiry.application.port.in.InquiryUseCase;
import com.pickong.inquiry.application.port.in.InquiryWithdrawalUseCase;
import com.pickong.inquiry.application.port.out.InquiryPersistencePort;
import com.pickong.inquiry.domain.InquiryErrorCode;
import com.pickong.inquiry.domain.policy.InquiryContentPolicy;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InquiryService implements InquiryUseCase, InquiryWithdrawalUseCase {

    static final int PAGE_SIZE = 20;
    /** 페이지 번호 상한. 너무 큰 offset 조회를 막음 */
    static final int MAX_PAGE = 10_000;

    private final InquiryPersistencePort inquiries;

    public InquiryService(InquiryPersistencePort inquiries) {
        this.inquiries = inquiries;
    }

    @Override
    @Transactional
    public InquiryView create(long userId, InquiryType type, String content) {
        if (type == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        UUID id = inquiries.insert(userId, type, InquiryContentPolicy.normalize(content));
        return detail(userId, id);
    }

    @Override
    public InquiryPage list(long userId, int page) {
        if (page < 0 || page > MAX_PAGE) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        // 한 건 더 읽어 다음 쪽이 있는지 판단
        List<InquiryView> rows = inquiries.findOwnedPage(userId, page * PAGE_SIZE, PAGE_SIZE + 1);
        boolean hasNext = rows.size() > PAGE_SIZE;
        return new InquiryPage(List.copyOf(rows.subList(0, Math.min(PAGE_SIZE, rows.size()))), hasNext);
    }

    @Override
    public InquiryView detail(long userId, UUID inquiryId) {
        return inquiries.findOwned(userId, inquiryId)
                .orElseThrow(() -> new BusinessException(InquiryErrorCode.INQUIRY_NOT_FOUND));
    }

    @Override
    @Transactional
    public void cancel(long userId, UUID inquiryId) {
        if (inquiries.cancel(userId, inquiryId)) {
            return;
        }
        // 바뀐 행이 없으면 문의가 없는 것인지 접수 중이 아닌 것인지 구분
        detail(userId, inquiryId);
        throw new BusinessException(InquiryErrorCode.INQUIRY_NOT_CANCELLABLE);
    }

    @Override
    @Transactional
    public void eraseContentOf(long userId) {
        inquiries.replaceContent(userId, InquiryContentPolicy.ERASED_CONTENT);
    }
}
