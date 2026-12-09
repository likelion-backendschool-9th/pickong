package com.pickong.feed.application.dto;

/**
 * 관리자 게시물 상세(#578): 목록과 같은 관리 정보(숨김 · 신고 수 · 작성자 내부 id) + 게시물 내용.
 * 내용은 작성자 본인이 보는 것과 같게 조립합니다(작성자의 비공개 장소 포함). 공개 범위 · 숨김은 따지지 않습니다.
 *
 * @param summary 목록 한 줄과 같은 관리 정보
 * @param view    게시물 내용(사진 서명 주소 · 텍스트 · 장소 · 작성자)
 */
public record AdminFeedDetail(AdminFeedView summary, FeedView view) {
}
