package com.pickong.feed.adapter.in.web.request;

import com.pickong.feed.application.dto.FeedSectionCommand;
import java.util.List;
import java.util.UUID;

/** 요청의 장소 카드 → 커맨드 카드 (#308). 장소 id 형식은 @Pattern으로 이미 확인함 */
final class FeedSectionInputs {

    private FeedSectionInputs() {
    }

    static List<FeedSectionCommand> from(List<FeedSectionRequest> sections) {
        return sections.stream()
                .map(s -> new FeedSectionCommand(s.placeId() == null ? null : UUID.fromString(s.placeId()),
                        s.content(), s.mediaFileIds()))
                .toList();
    }
}
