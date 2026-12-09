package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.CollectionRatingResult;
import java.math.BigDecimal;

/** 구매를 유지한 회원이 유료 컬렉션 별점을 남기거나 바꿉니다. */
public interface CollectionRatingUseCase {

    CollectionRatingResult rate(long userId, String collectionId, BigDecimal score);
}
