package com.pickong.feed.adapter.in.web.request;

import com.pickong.feed.application.dto.FeedItemInput;
import com.pickong.feed.domain.model.FeedItemType;
import java.util.List;
import java.util.UUID;

/**
 * 요청의 항목을 커맨드 모양(FeedItemInput 목록)으로 바꿈 (#308)
 * items(사진 · 포스트잇)를 받고, 예전 형식 photos(사진 + 장소, #214) · mediaFileIds(장소 없는 사진)도 사진 항목으로 받음
 */
final class FeedItemInputs {

    private FeedItemInputs() {
    }

    static List<FeedItemInput> from(List<FeedItemRequest> items, List<FeedPhotoRequest> photos, List<Long> mediaFileIds) {
        if (items != null) {
            return items.stream()
                    .map(i -> new FeedItemInput(i.type(), i.mediaFileId(), uuid(i.placeId()), i.itemText()))
                    .toList();
        }
        if (photos != null) {
            return photos.stream()
                    .map(p -> new FeedItemInput(FeedItemType.PHOTO, p.mediaFileId(), uuid(p.placeId()), null))
                    .toList();
        }
        return mediaFileIds == null ? List.of() : mediaFileIds.stream()
                .map(id -> new FeedItemInput(FeedItemType.PHOTO, id, null, null))
                .toList();
    }

    /** 몇 가지 입력 형식을 보냈는지 (둘 이상이면 어느 쪽을 써야 할지 몰라 거절함) */
    static long inputCount(Object... inputs) {
        return java.util.Arrays.stream(inputs).filter(java.util.Objects::nonNull).count();
    }

    // 형식은 @Pattern으로 이미 확인함
    private static UUID uuid(String value) {
        return value == null ? null : UUID.fromString(value);
    }
}
