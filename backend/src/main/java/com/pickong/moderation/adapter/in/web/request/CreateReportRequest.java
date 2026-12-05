package com.pickong.moderation.adapter.in.web.request;

/**
 * 회원 신고 요청. 본문 · 작성자 · 신고자 id는 필드가 아니라서 저장하지 않습니다.
 *
 * @param targetId 게시물(POST · FEED)이면 게시물 공개 id(UUID, 게시물 API의 id, #200), 댓글(COMMENT)이면 댓글 id
 */
public record CreateReportRequest(String targetType, String targetId, String reason, String detail) {
}
