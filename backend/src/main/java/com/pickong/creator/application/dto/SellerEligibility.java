package com.pickong.creator.application.dto;

import com.pickong.creator.domain.vo.CreatorStatus;

public record SellerEligibility(boolean activeMember, CreatorStatus qualificationStatus, Long creatorId) {
    public boolean canSell() {
        return activeMember && qualificationStatus == CreatorStatus.APPROVED;
    }
}
