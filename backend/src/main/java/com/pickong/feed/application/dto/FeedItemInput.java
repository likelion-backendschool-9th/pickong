package com.pickong.feed.application.dto;

import com.pickong.feed.domain.model.FeedItemType;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 게시물 작성 · 수정 요청의 항목 하나 (#308). 장소는 공개 id라 서비스가 내부 id로 바꿈
 *
 * @param type        사진 또는 포스트잇
 * @param mediaFileId 사진 id. 포스트잇은 null
 * @param placeId     장소 공개 id. 없으면 null
 * @param text        사진 본문 또는 포스트잇 내용
 */
public record FeedItemInput(FeedItemType type, Long mediaFileId, UUID placeId, String text) {

    /**
     * 사진만 있는 항목 목록 (본문 나누기 끔, 사진 본문 없음). 예전 형식 · 테스트에서 씀
     *
     * @param photoPlaceIds 사진마다 붙인 장소 공개 id. mediaFileIds와 같은 순서, 짧거나 null이면 남은 사진은 장소 없음
     */
    public static List<FeedItemInput> photos(List<Long> mediaFileIds, List<UUID> photoPlaceIds) {
        if (mediaFileIds == null) {
            return List.of();
        }
        List<UUID> places = photoPlaceIds == null ? List.of() : photoPlaceIds;
        return java.util.stream.IntStream.range(0, mediaFileIds.size())
                .mapToObj(i -> new FeedItemInput(FeedItemType.PHOTO, mediaFileIds.get(i), i < places.size() ? places.get(i) : null, null))
                .toList();
    }

    /** 항목 중 사진 id만 순서대로 (사진 확인 · 다른 게시물 사용 확인에 씀) */
    public static List<Long> mediaFileIds(List<FeedItemInput> items) {
        return items == null ? List.of() : items.stream()
                .filter(i -> i.type() == FeedItemType.PHOTO)
                .map(FeedItemInput::mediaFileId)
                .filter(Objects::nonNull)
                .toList();
    }
}
