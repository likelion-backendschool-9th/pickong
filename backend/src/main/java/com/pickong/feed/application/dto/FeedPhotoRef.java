package com.pickong.feed.application.dto;

/**
 * 조회 SQL이 읽은 게시물 사진 한 장 (아직 주소로 바꾸기 전)
 *
 * @param storageKey    저장소 파일 이름 (media_files.storage_key). 서비스가 서명 주소로 바꿈 (#231)
 * @param placePublicId 이 사진에 붙인 장소의 공개 id. 없거나 보는 사람이 볼 수 없으면 null
 * @param sortOrder     사진 · 텍스트를 합친 항목 순서 (#308)
 * @param caption       한마디 (본문 나누기를 켰을 때만, 없으면 null, #308)
 * @param mediaFileId   사진 기록 id (media_files.id). 작성자 본인에게만 응답으로 내보냄 (수정할 때 남길 사진을 다시 보내려고, #327)
 */
public record FeedPhotoRef(String storageKey, String placePublicId, int sortOrder, String caption, long mediaFileId) {
}
