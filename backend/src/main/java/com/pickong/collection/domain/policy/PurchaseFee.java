package com.pickong.collection.domain.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 구매 시점 수수료. 율은 그대로 두고 금액만 원 단위 HALF_UP으로 계산합니다. */
public final class PurchaseFee {
    private PurchaseFee() {
    }

    public static int amount(int price, BigDecimal feeRate) {
        return new BigDecimal(price).multiply(feeRate).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }
}
