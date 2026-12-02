package com.pickong.feed.domain.event;

/**
 * 댓글 좋아요를 저장했습니다. 커밋 후에 notification이 받아 댓글 작성자에게 알립니다 (#319).
 *
 * @param commentId       댓글 id
 * @param commentAuthorId 댓글 작성자 id
 * @param likerId         좋아요한 회원 id
 */
public record CommentLikedEvent(long commentId, long commentAuthorId, long likerId) {
}
