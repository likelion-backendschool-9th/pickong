package com.pickong.feed.application.port.in;

import com.pickong.feed.application.dto.CommentPage;
import com.pickong.feed.application.dto.CommentThread;
import com.pickong.feed.application.dto.CommentSort;
import com.pickong.feed.application.dto.CreateCommentCommand;
import com.pickong.feed.application.dto.UpdateCommentCommand;
import com.pickong.feed.domain.model.Comment;

public interface CommentUseCase {

    // cursor: 마지막으로 조회한 commentId (첫 요청 시 null)
    CommentPage getComments(Long feedId, Long cursor, int limit);

    // 정렬을 정하지 않으면 오래된순 (#225)
    CommentPage getComments(Long feedId, Long cursor, int limit, Long viewerId, boolean admin);

    CommentPage getComments(Long feedId, Long cursor, int limit, Long viewerId, boolean admin, CommentSort sort);

    CommentPage getReplies(Long feedId, Long commentId, Long cursor, int limit);

    CommentPage getReplies(Long feedId, Long commentId, Long cursor, int limit, Long viewerId, boolean admin);

    /**
     * 댓글 하나를 그 자리(답글이면 원래 댓글과 함께)로 읽습니다 (#319). 목록과 같은 기준으로 볼 수 없으면 404 COMMENT_NOT_FOUND.
     */
    CommentThread getThread(Long feedId, Long commentId, Long viewerId, boolean admin);

    Comment createComment(Long feedId, CreateCommentCommand command);

    Comment updateComment(Long feedId, Long commentId, Long userId, UpdateCommentCommand command);

    void deleteComment(Long feedId, Long commentId, Long userId);
}
