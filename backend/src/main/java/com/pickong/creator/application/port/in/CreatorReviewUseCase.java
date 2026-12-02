package com.pickong.creator.application.port.in;

import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.application.dto.CreatorApplicationView;
import java.util.List;
import java.util.UUID;

public interface CreatorReviewUseCase {

    List<AdminCreatorApplicationView> applications(long adminId, ApplicationList list);

    long pendingCount(long adminId);

    CreatorApplicationView review(long adminId, ReviewCommand command);

    AdminCreatorApplicationView reviewWithApplicant(long adminId, ReviewCommand command);

    enum ApplicationList {
        PENDING,
        REVIEWED
    }

    record ReviewCommand(UUID applicationId, boolean approve, String rejectReason) {
    }
}
