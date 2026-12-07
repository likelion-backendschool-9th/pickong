package com.pickong.collection.application.dto;

import java.util.Collection;

/** 원 단위 정수. 판매 수수료는 저장된 fee_amount의 합이고, 환불 줄은 음수로 더합니다. */
public record SalesAmounts(long salesCount, long gross, long refundCount, long refund, long net, long fee,
        long refundedFee, long netFee, long creatorShare) {

    public static SalesAmounts zero() {
        return new SalesAmounts(0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    public static SalesAmounts sum(Collection<SalesAmounts> rows) {
        SalesAmounts total = zero();
        for (SalesAmounts row : rows) {
            total = total.plus(row);
        }
        return total;
    }

    public SalesAmounts plus(SalesAmounts other) {
        return new SalesAmounts(
                salesCount + other.salesCount,
                gross + other.gross,
                refundCount + other.refundCount,
                refund + other.refund,
                net + other.net,
                fee + other.fee,
                refundedFee + other.refundedFee,
                netFee + other.netFee,
                creatorShare + other.creatorShare);
    }
}
