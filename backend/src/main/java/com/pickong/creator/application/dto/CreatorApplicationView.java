package com.pickong.creator.application.dto;

import com.pickong.creator.domain.model.CreatorApplication;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CreatorApplicationView(UUID publicId, CreatorApplicationCategory category, String intro, String plan,
        String channelUrl, CreatorApplicationStatus status, OffsetDateTime submittedAt, OffsetDateTime reviewedAt,
        String rejectReason) {

    public static CreatorApplicationView from(CreatorApplication application) {
        return new CreatorApplicationView(application.getPublicId(), application.getCategory(), application.getIntro(),
                application.getPlan(), application.getChannelUrl(), application.getStatus(), application.getSubmittedAt(),
                application.getReviewedAt(), application.getRejectionReason());
    }
}
