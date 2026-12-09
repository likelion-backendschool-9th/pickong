package com.pickong.collection.application.dto;

import java.math.BigDecimal;

/**
 * 컬렉션 카드의 별점과 판매 수.
 * 판매 수는 환불되지 않은 ACTIVE 구매만 세고, 별점이 없으면 평균은 null입니다.
 * 무료 컬렉션도 0과 null을 채우며, 화면은 유료일 때만 보여 줍니다.
 */
public record CollectionStats(BigDecimal ratingAverage, int ratingCount, long salesCount) {

    public CollectionStats {
        if (ratingCount < 0 || salesCount < 0) {
            throw new IllegalArgumentException("별점 수와 판매 수는 0 이상이어야 합니다.");
        }
        if (ratingCount == 0) {
            ratingAverage = null;
        }
    }

    public static CollectionStats none() {
        return new CollectionStats(null, 0, 0);
    }
}
