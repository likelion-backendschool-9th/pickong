package com.pickong.creator.application.port.in;

import com.pickong.creator.application.dto.SellerEligibility;

public interface SellerQueryUseCase {
    /**
     * 호출자 트랜잭션에서 회원, 크리에이터 순으로 잠근 뒤 등급 수수료율을 읽습니다.
     * 등급이 없거나 등급 행이 없으면 {@code feeRate}는 null입니다.
     */
    SellerEligibility lockEligibility(long userId);

    /**
     * 상세 조회용 판매 자격. 회원과 크리에이터 행을 잠그지 않습니다.
     * 등급이 없거나 등급 행이 없으면 {@code feeRate}는 null입니다.
     */
    SellerEligibility readEligibility(long userId);
}
