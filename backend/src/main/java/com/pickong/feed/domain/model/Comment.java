package com.pickong.feed.domain.model;

import java.time.OffsetDateTime;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 댓글 애그리거트. 게시물과 별도 애그리거트이며 feedId로만 참조합니다.
 * parentId가 있으면 대댓글입니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Comment {
    private Long id;
    private Long feedId;
    private Long userId;
    private Long parentId;
    private String content;
    private long likeCount;
    // DB에 저장되지 않는 집계 필드 — 목록 조회 시 서브쿼리로 계산됨
    private long replyCount;
    private OffsetDateTime hiddenAt;
    private OffsetDateTime deletedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public static Comment create(Long feedId, Long userId, Long parentId, String content) {
        return Comment.builder()
                .feedId(feedId)
                .userId(userId)
                .parentId(parentId)
                .content(content)
                .likeCount(0)
                .build();
    }

    public void update(String content) {
        this.content = content;
    }

    public boolean isReply() {
        return parentId != null;
    }

    /**
     * 숨긴 댓글의 내용과 작성자를 가려야 하는지 (#233)
     * 목록에는 자리가 남고 작성자 본인과 관리자만 내용을 봄. 삭제된 댓글은 삭제 표시가 우선
     */
    public boolean isMaskedFor(Long viewerId, boolean admin) {
        return hiddenAt != null && deletedAt == null && !admin && !userId.equals(viewerId);
    }

    public boolean changeHidden(boolean hidden, OffsetDateTime now) {
        if (deletedAt != null) throw new BusinessException(FeedErrorCode.COMMENT_NOT_FOUND);
        if ((hiddenAt != null) == hidden) return false;
        hiddenAt = hidden ? now : null;
        updatedAt = now;
        return true;
    }

    // 삭제된 댓글이면 없는 댓글과 같게 404로 막음 (삭제됐다는 사실도 드러내지 않음)
    public void ensureNotDeleted() {
        if (deletedAt != null) {
            throw new BusinessException(FeedErrorCode.COMMENT_NOT_FOUND);
        }
    }
}
