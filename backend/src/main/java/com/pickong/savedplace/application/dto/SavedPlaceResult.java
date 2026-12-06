package com.pickong.savedplace.application.dto;

import java.time.OffsetDateTime;

/**
 * 내 저장 장소 한 건.
 *
 * @param visitStatus VisitStatus 이름
 * @param source      SavedPlaceSource 이름 (saved_places.source_type)
 * @param sourceRefId FEED면 원본 게시물 공개 id, LINK_IMPORT면 원문 URL. 없으면 null
 * @param sourceLabel 저장할 때 받은 출처 문구. 없으면 null
 * @param photo       내가 올린 사진 (#292). 없으면 null. 장소 기본 사진(place.imageUrl)과 별개이고, 화면은 내 사진을 먼저 보여 줍니다.
 *                    지금은 장소당 1장이라 한 장만 담습니다 (여러 장으로 늘리면 목록으로 바꿈)
 */
public record SavedPlaceResult(
        long id,
        SavedPlaceInfo place,
        String visitStatus,
        String memo,
        String source,
        String sourceRefId,
        String sourceLabel,
        OffsetDateTime savedAt,
        SavedPlacePhotoResult photo) {

    public SavedPlaceResult withPhoto(SavedPlacePhotoResult signedPhoto) {
        return new SavedPlaceResult(id, place, visitStatus, memo, source, sourceRefId, sourceLabel, savedAt, signedPhoto);
    }
}
