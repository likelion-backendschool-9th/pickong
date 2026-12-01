package com.pickong.feed.application.dto;

/**
 * 조회 SQL이 읽은 게시물 사진 한 장 (아직 주소로 바꾸기 전)
 *
 * @param storageKey    저장소 파일 이름 (media_files.storage_key). 서비스가 서명 주소로 바꿈 (#231)
 * @param sectionId     사진이 속한 장소 카드 (feed_sections.id, #308)
 * @param placePublicId 이 사진에 붙인 장소의 공개 id. 없거나 보는 사람이 볼 수 없으면 null
 */
public record FeedPhotoRef(String storageKey, String placePublicId, Long sectionId) {
}
