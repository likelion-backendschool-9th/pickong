package com.pickong.feed.application.port.out;

import com.pickong.feed.application.dto.CommentSort;
import com.pickong.feed.domain.model.Comment;

import java.util.Collection;
import java.util.List;
import java.time.OffsetDateTime;

public interface CommentRepository {
    Comment save(Comment comment);

    // feedId에 속한 최상위 댓글 목록 (cursor 이후 limit+1개)
    // 최상위 댓글. sort가 OLDEST면 id > cursor 오름차순, NEWEST면 id < cursor 내림차순
    // excludedAuthorIds: 차단 사이인 회원. 그 사람의 댓글 · 답글은 목록과 답글 수에서 빠짐 (비면 빼지 않음)
    List<Comment> findByFeedId(Long feedId, Long cursor, int limit, Long viewerId, boolean admin, CommentSort sort,
            Collection<Long> excludedAuthorIds);

    // commentId 아래 대댓글 목록 (cursor 이후 limit+1개)
    List<Comment> findRepliesByParentId(Long parentId, Long cursor, int limit, Long viewerId, boolean admin,
            Collection<Long> excludedAuthorIds);

    Comment findById(Long commentId);

    // 댓글 하나 + 목록과 같은 기준의 답글 수 (excludedAuthorIds의 답글은 세지 않음). 없으면 COMMENT_NOT_FOUND
    Comment findByIdWithReplyCount(Long commentId, Long viewerId, boolean admin, Collection<Long> excludedAuthorIds);

    Comment findByIdForUpdate(Long commentId);

    boolean updateHiddenAt(long commentId, OffsetDateTime previous, OffsetDateTime hiddenAt, OffsetDateTime now);

    void deleteById(Long commentId);

    void incrementLikeCount(Long commentId);

    void decrementLikeCount(Long commentId);
}
