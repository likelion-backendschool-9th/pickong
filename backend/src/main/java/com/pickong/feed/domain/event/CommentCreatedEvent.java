package com.pickong.feed.domain.event;

/**
 * 댓글(답글 포함)을 저장했습니다. 커밋 후에 notification이 받아 게시물 작성자와, 답글이면 원래 댓글 작성자에게 알립니다 (#319).
 *
 * @param commentId      새 댓글 id
 * @param feedId         게시물 내부 id
 * @param feedOwnerId    게시물 작성자 id
 * @param authorId       새 댓글 작성자 id
 * @param parentAuthorId 답글이면 원래 댓글 작성자 id, 댓글이면 null
 */
public record CommentCreatedEvent(long commentId, long feedId, long feedOwnerId, long authorId, Long parentAuthorId) {
}
