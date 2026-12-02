package com.pickong.feed.application.dto;

import com.pickong.feed.domain.model.Comment;

/**
 * 댓글 하나와 그 자리 (알림에서 댓글로 바로 갈 때, #319).
 *
 * @param comment 최상위 댓글. 찾는 댓글이 답글이면 그 원래 댓글 (답글 수 포함)
 * @param reply   찾는 댓글이 답글이면 그 답글, 최상위 댓글이면 null
 */
public record CommentThread(Comment comment, Comment reply) {
}
