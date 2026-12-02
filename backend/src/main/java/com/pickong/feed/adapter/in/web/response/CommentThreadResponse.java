package com.pickong.feed.adapter.in.web.response;

/**
 * 댓글 하나 조회 응답 (#319, 알림에서 댓글로 바로 갈 때).
 *
 * @param comment 최상위 댓글. 찾는 댓글이 답글이면 그 원래 댓글 (지웠으면 deleted=true)
 * @param reply   찾는 댓글이 답글이면 그 답글, 아니면 null
 */
public record CommentThreadResponse(CommentResponse comment, CommentResponse reply) {
}
