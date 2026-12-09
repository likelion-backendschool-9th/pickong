package com.pickong.feed.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.AdminFeedDetail;
import com.pickong.feed.application.dto.AdminFeedView;
import com.pickong.feed.application.port.in.FeedAdminQueryUseCase;
import com.pickong.feed.application.port.in.FeedViewUseCase;
import com.pickong.feed.application.port.out.AdminFeedQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.domain.model.Feed;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FeedAdminQueryService implements FeedAdminQueryUseCase {
    private final AdminFeedQueryPort feeds;
    private final FeedRepository feedRepository;
    private final FeedViewUseCase feedViews;

    public FeedAdminQueryService(AdminFeedQueryPort feeds, FeedRepository feedRepository, FeedViewUseCase feedViews) {
        this.feeds = feeds;
        this.feedRepository = feedRepository;
        this.feedViews = feedViews;
    }

    @Override
    public long countHiddenContent() {
        return feeds.countHiddenContent();
    }

    @Override
    public List<AdminFeedView> list(String query) {
        String search = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        // 현재 계약은 페이지 없는 전체 목록입니다. mock과 동일하게 제목·닉네임을 문자 그대로 검색합니다.
        return feeds.findAll().stream().filter(feed -> search.isEmpty()
                || (feed.title() + (feed.author() == null ? "" : feed.author().nickname()))
                        .toLowerCase(Locale.ROOT).contains(search)).toList();
    }

    /**
     * 1. 관리 정보(목록과 같은 쿼리, 삭제된 게시물은 없음) → 2. 게시물 → 3. 작성자 본인 기준으로 내용 조립.
     * 작성자 기준이라 작성자만 볼 수 있는 장소(비공개 직접 등록 장소)도 보입니다. 본인 전용 값(사진 id, 좋아요 · 북마크 여부)은
     * 응답에서 뺍니다.
     */
    @Override
    public AdminFeedDetail detail(UUID publicId) {
        AdminFeedView summary = feeds.findByPublicId(publicId)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_NOT_FOUND));
        Long feedId = feedRepository.findIdByPublicId(publicId)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_NOT_FOUND));
        Feed feed = feedRepository.findById(feedId);
        if (feed.getDeletedAt() != null) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        }
        return new AdminFeedDetail(summary, feedViews.viewOf(feed, feed.getUserId()));
    }
}
