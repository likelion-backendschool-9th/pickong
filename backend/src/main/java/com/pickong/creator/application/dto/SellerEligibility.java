package com.pickong.creator.application.dto;

import com.pickong.creator.domain.vo.CreatorStatus;
import java.math.BigDecimal;

/**
 * 판매 자격과 구매 시점 수수료 조회 결과.
 * <p>{@code feeRate}는 등급이 없을 때 null입니다. 호출자가 대체 수수료를 만들지 않습니다.
 * <p>{@link #canSell()}은 회원 활성과 승인 자격만 봅니다.
 */
public record SellerEligibility(boolean activeMember, CreatorStatus qualificationStatus, Long creatorId,
        Long gradeId, BigDecimal feeRate) {
    public boolean canSell() {
        return activeMember && qualificationStatus == CreatorStatus.APPROVED;
    }
}
