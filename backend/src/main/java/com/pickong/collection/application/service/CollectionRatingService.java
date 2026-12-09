package com.pickong.collection.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.COLLECTION_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.INVALID_RATING;
import static com.pickong.collection.domain.CollectionErrorCode.RATING_PAID_ONLY;
import static com.pickong.collection.domain.CollectionErrorCode.RATING_REQUIRES_PURCHASE;

import com.pickong.collection.application.dto.CollectionRatingResult;
import com.pickong.collection.application.port.in.CollectionRatingUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionRatingPort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.Collection;
import com.pickong.common.error.BusinessException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 별점은 환불되지 않은 구매가 있는 회원만 남깁니다. 컬렉션을 먼저 잠그고 그 다음 구매 행을 잠급니다.
 * 환불은 구매 행만 잠근 뒤 점수를 지우므로, 같은 구매를 두고 서로 기다리지 않습니다.
 */
@Service
public class CollectionRatingService implements CollectionRatingUseCase {

    private final CollectionPersistencePort collections;
    private final PurchasePersistencePort purchases;
    private final CollectionRatingPort ratings;
    private final Clock clock;

    public CollectionRatingService(CollectionPersistencePort collections, PurchasePersistencePort purchases,
            CollectionRatingPort ratings, Clock clock) {
        this.collections = collections;
        this.purchases = purchases;
        this.ratings = ratings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CollectionRatingResult rate(long userId, String collectionId, BigDecimal rawScore) {
        int score = score(rawScore);
        Collection collection = collections.findActiveForUpdate(CollectionInputs.publicId(collectionId))
                .orElseThrow(() -> new BusinessException(COLLECTION_NOT_FOUND));
        boolean purchased = purchases.findActiveForUpdate(userId, collection.getId()).isPresent();
        if (!purchased && collection.getHiddenAt() != null && !collection.getOwnerId().equals(userId)) {
            throw new BusinessException(COLLECTION_NOT_FOUND);
        }
        if (collection.getPrice() == null) {
            throw new BusinessException(RATING_PAID_ONLY);
        }
        if (!purchased) {
            throw new BusinessException(RATING_REQUIRES_PURCHASE);
        }
        OffsetDateTime at = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        ratings.save(collection.getId(), userId, score, at);
        return new CollectionRatingResult(score, ratings.stats(collection.getId()));
    }

    /** 1~5 정수만 받음. 4.0은 되고 4.5는 안 됨. */
    static int score(BigDecimal raw) {
        if (raw == null || raw.stripTrailingZeros().scale() > 0) {
            throw new BusinessException(INVALID_RATING);
        }
        int score;
        try {
            score = raw.intValueExact();
        } catch (ArithmeticException exception) {
            throw new BusinessException(INVALID_RATING);
        }
        if (score < 1 || score > 5) {
            throw new BusinessException(INVALID_RATING);
        }
        return score;
    }
}
