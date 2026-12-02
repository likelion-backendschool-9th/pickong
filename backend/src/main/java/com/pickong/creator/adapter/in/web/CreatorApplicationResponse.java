package com.pickong.creator.adapter.in.web;

import com.pickong.creator.application.dto.CreatorApplicationView;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CreatorApplicationResponse(UUID id, CreatorApplicationCategory category, String channelUrl,
        String intro, String plan, CreatorApplicationStatus status, OffsetDateTime submittedAt, OffsetDateTime reviewedAt,
        String rejectReason) {

    static CreatorApplicationResponse from(CreatorApplicationView view) {
        return new CreatorApplicationResponse(view.publicId(), view.category(), view.channelUrl(), view.intro(),
                view.plan(), view.status(), view.submittedAt(), view.reviewedAt(), view.rejectReason());
    }
}
