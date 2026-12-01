package com.pickong.feed.adapter.in.web.request;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 요청의 사진 목록을 커맨드 모양(사진 id 목록 + 같은 순서의 장소 공개 id 목록)으로 바꿈
 * photos(사진 + 장소)를 받고, 프론트가 바뀌기 전까지는 예전 mediaFileIds(장소 없음)도 받음 (#214)
 */
record FeedPhotoInputs(List<Long> mediaFileIds, List<UUID> placeIds) {

    static FeedPhotoInputs from(List<FeedPhotoRequest> photos, List<Long> legacyMediaFileIds) {
        if (photos == null) {
            return new FeedPhotoInputs(legacyMediaFileIds, List.of());
        }
        List<Long> mediaFileIds = new ArrayList<>(photos.size());
        List<UUID> placeIds = new ArrayList<>(photos.size());
        for (FeedPhotoRequest photo : photos) {
            mediaFileIds.add(photo.mediaFileId());
            // 형식은 @Pattern으로 이미 확인함
            placeIds.add(photo.placeId() == null ? null : UUID.fromString(photo.placeId()));
        }
        return new FeedPhotoInputs(mediaFileIds, placeIds);
    }
}
