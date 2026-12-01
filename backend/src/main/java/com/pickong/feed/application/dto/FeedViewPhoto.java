package com.pickong.feed.application.dto;

/**
 * 화면에 보여 줄 사진 한 장
 *
 * @param url           사진을 볼 서명 주소 (1시간 유효, 30분 단위로 같은 주소, #231)
 * @param sectionId     사진이 속한 장소 카드 (feed_sections.id, 응답에는 내보내지 않음, #308)
 * @param placePublicId 이 사진에 붙인 장소의 공개 id. 장소를 안 붙였거나, 그 장소를 보는 사람이 볼 수 없으면(삭제 · 남의 비공개) null
 */
public record FeedViewPhoto(String url, String placePublicId, Long sectionId) {
}
