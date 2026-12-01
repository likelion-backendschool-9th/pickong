package com.pickong.creator.adapter.in.web.admin;

import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminCreatorApplicationResponse(UUID id, Applicant applicant, CreatorApplicationCategory category,
        String channelUrl, String intro, String plan, CreatorApplicationStatus status, boolean reviewable,
        OffsetDateTime submittedAt, OffsetDateTime reviewedAt, String rejectReason) {

    static AdminCreatorApplicationResponse from(AdminCreatorApplicationView view) {
        var application = view.application();
        String nickname = view.displayName() == null || view.displayName().isBlank()
                ? view.username() : view.displayName();
        return new AdminCreatorApplicationResponse(application.publicId(),
                new Applicant(view.username(), nickname, view.profileImageUrl()), application.category(),
                application.channelUrl(), application.intro(), application.plan(), application.status(),
                view.reviewable(), application.submittedAt(), application.reviewedAt(), application.rejectReason());
    }

    public record Applicant(String username, String nickname, String profileImageUrl) { }
}
