package com.pickong.feed.application.port.in;

import com.pickong.feed.application.dto.CommentPage;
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

    Comment createComment(Long feedId, CreateCommentCommand command);

    Comment updateComment(Long feedId, Long commentId, Long userId, UpdateCommentCommand command);

    void deleteComment(Long feedId, Long commentId, Long userId);
}
