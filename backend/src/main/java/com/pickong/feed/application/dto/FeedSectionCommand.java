package com.pickong.feed.application.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 작성 · 수정 요청의 장소 카드 하나 (#308)
 *
 * @param placeId      카드 장소의 공개 id. 없으면 null
 * @param content      카드 본문. 본문 나누기를 껐으면 null
 * @param mediaFileIds 카드의 사진 (올린 순서). 없으면 빈 목록
 */
public record FeedSectionCommand(UUID placeId, String content, List<Long> mediaFileIds) {

    public FeedSectionCommand {
        mediaFileIds = mediaFileIds == null ? List.of() : List.copyOf(mediaFileIds);
    }

    /**
     * 예전 입력(사진 목록 + 사진별 장소) → 카드 목록. 프론트 작성 화면이 카드로 바뀌기 전까지 씀
     * 1. 순서대로 보면서 앞 사진과 장소가 다르면 새 카드 (V44 마이그레이션과 같은 규칙) → 2. 사진이 없으면 장소 없는 카드 하나
     *
     * @param placeIds mediaFileIds와 같은 순서의 장소 공개 id. 짧거나 null이면 남은 사진은 장소 없음
     */
    public static List<FeedSectionCommand> fromPhotos(List<Long> mediaFileIds, List<UUID> placeIds) {
        List<Long> ids = mediaFileIds == null ? List.of() : mediaFileIds;
        List<UUID> places = placeIds == null ? List.of() : placeIds;
        if (ids.isEmpty()) {
            return List.of(new FeedSectionCommand(null, null, List.of()));
        }
        List<FeedSectionCommand> sections = new ArrayList<>();
        UUID currentPlace = null;
        List<Long> currentPhotos = null;
        for (int i = 0; i < ids.size(); i++) {
            UUID place = i < places.size() ? places.get(i) : null;
            if (currentPhotos == null || !Objects.equals(place, currentPlace)) {
                if (currentPhotos != null) {
                    sections.add(new FeedSectionCommand(currentPlace, null, currentPhotos));
                }
                currentPlace = place;
                currentPhotos = new ArrayList<>();
            }
            currentPhotos.add(ids.get(i));
        }
        sections.add(new FeedSectionCommand(currentPlace, null, currentPhotos));
        return sections;
    }

    /** 모든 카드의 사진을 순서대로 이어 붙임 (사진 확인은 게시물 단위로 한 번에 함) */
    public static List<Long> allMediaFileIds(List<FeedSectionCommand> sections) {
        return sections.stream().flatMap(section -> section.mediaFileIds().stream()).toList();
    }
}
