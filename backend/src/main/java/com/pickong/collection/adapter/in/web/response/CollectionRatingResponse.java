package com.pickong.collection.adapter.in.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pickong.collection.application.dto.CollectionRatingResult;
import com.pickong.collection.application.dto.CollectionStats;
import java.math.BigDecimal;

/** 저장한 별점과 그 컬렉션의 평균 · 참여 수 · 판매 수. */
public record CollectionRatingResponse(
        int score,
        @JsonInclude(JsonInclude.Include.ALWAYS) BigDecimal ratingAverage,
        int ratingCount,
        long salesCount) {

    public static CollectionRatingResponse from(CollectionRatingResult result) {
        CollectionStats stats = result.stats();
        return new CollectionRatingResponse(result.score(), stats.ratingAverage(), stats.ratingCount(), stats.salesCount());
    }
}
