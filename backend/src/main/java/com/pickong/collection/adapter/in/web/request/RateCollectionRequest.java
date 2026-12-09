package com.pickong.collection.adapter.in.web.request;

import java.math.BigDecimal;

/** PUT /collections/{collectionId}/rating. score는 1~5 정수. */
public record RateCollectionRequest(BigDecimal score) {
}
