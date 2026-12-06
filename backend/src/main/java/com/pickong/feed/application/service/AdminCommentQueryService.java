package com.pickong.feed.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.feed.application.dto.AdminCommentPage;
import com.pickong.feed.application.port.in.AdminCommentQueryUseCase;
import com.pickong.feed.application.port.out.AdminCommentQueryPort;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminCommentQueryService implements AdminCommentQueryUseCase {

    private static final int PAGE_SIZE = 50;
    private static final int MAX_PAGE = 10_000;

    private final AdminCommentQueryPort comments;

    public AdminCommentQueryService(AdminCommentQueryPort comments) {
        this.comments = comments;
    }

    @Override
    public AdminCommentPage list(String query, String filter, int page) {
        String selected = filter == null || filter.isBlank() ? "ALL" : filter;
        if (!List.of("ALL", "REPORTED", "HIDDEN").contains(selected) || page < 0 || page > MAX_PAGE) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        // 다음 쪽이 있는지 알기 위해 하나 더 읽음
        List<AdminCommentPage.Item> items = comments.find(query == null ? "" : query.strip(),
                selected.equals("REPORTED"), selected.equals("HIDDEN"), PAGE_SIZE + 1, (long) page * PAGE_SIZE);
        boolean hasNext = items.size() > PAGE_SIZE;
        return new AdminCommentPage(hasNext ? items.subList(0, PAGE_SIZE) : items, hasNext);
    }
}
