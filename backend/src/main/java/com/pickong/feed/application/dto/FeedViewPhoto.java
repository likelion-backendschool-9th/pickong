package com.pickong.feed.application.dto;

/**
 * 화면에 보여 줄 사진 한 장
 *
 * @param url           사진을 볼 서명 주소 (1시간 유효, 30분 단위로 같은 주소, #231)
 * @param placePublicId 이 사진에 붙인 장소의 공개 id. 장소를 안 붙였거나, 그 장소를 보는 사람이 볼 수 없으면(삭제 · 남의 비공개) null
 * @param sortOrder     사진 · 텍스트를 합친 항목 순서 (#308)
 * @param caption       한마디 (없으면 null, #308)
 * @param mediaFileId   사진 기록 id. 보는 사람이 작성자 본인일 때만 값, 아니면 null (#327)
 */
public record FeedViewPhoto(String url, String placePublicId, int sortOrder, String caption, Long mediaFileId) {

    /** 한마디 · 순서 · 사진 id가 필요 없는 곳(테스트 등)에서 씀 */
    public FeedViewPhoto(String url, String placePublicId) {
        this(url, placePublicId, 0, null, null);
    }
}
