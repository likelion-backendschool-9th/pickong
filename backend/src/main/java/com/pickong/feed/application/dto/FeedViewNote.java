package com.pickong.feed.application.dto;

/**
 * 화면에 보여 줄 포스트잇 하나 (#308)
 *
 * @param sortOrder     사진 · 포스트잇을 합친 항목 순서
 * @param placePublicId 붙인 장소의 공개 id. 안 붙였거나 보는 사람이 볼 수 없으면(삭제 · 남의 비공개) null (사진별 장소와 같은 기준)
 * @param content       포스트잇 내용
 */
public record FeedViewNote(int sortOrder, String placePublicId, String content) {
}
