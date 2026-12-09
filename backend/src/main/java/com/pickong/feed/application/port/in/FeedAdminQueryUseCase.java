package com.pickong.feed.application.port.in;

import com.pickong.feed.application.dto.AdminFeedDetail;
import com.pickong.feed.application.dto.AdminFeedView;
import java.util.List;
import java.util.UUID;

/** 관리자 게시물 목록 · 상세. 숨김 처리는 FeedModerationUseCase입니다. */
public interface FeedAdminQueryUseCase {
    long countHiddenContent();

    List<AdminFeedView> list(String query);

    /**
     * 관리자 게시물 상세(#578). 관리자는 공개 범위(비공개 · 팔로워) · 숨김과 관계없이 봅니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 FEED_NOT_FOUND — 없거나 삭제된 게시물
     */
    AdminFeedDetail detail(UUID publicId);
}
