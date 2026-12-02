package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.dto.CreateCollectionCommand;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 컬렉션 만들기. 유료 가격은 판매 자격 확인(SellerQueryUseCase)이 생긴 뒤 받습니다. */
@Service
@Transactional
public class CollectionCommandService implements CollectionCommandUseCase {

    /** 공개 범위를 정하지 않았을 때 (ERD · DB 기본값, mock · 화면 기본값과 같음) */
    static final Visibility DEFAULT_VISIBILITY = Visibility.PRIVATE;

    private final UserQueryUseCase userQueryUseCase;
    private final CollectionPersistencePort collectionPersistencePort;

    public CollectionCommandService(UserQueryUseCase userQueryUseCase,
            CollectionPersistencePort collectionPersistencePort) {
        this.userQueryUseCase = userQueryUseCase;
        this.collectionPersistencePort = collectionPersistencePort;
    }

    @Override
    public CollectionResult create(CreateCollectionCommand command) {
        if (command.price() != null) {
            throw new BusinessException(CollectionErrorCode.PAID_COLLECTION_NOT_SUPPORTED);
        }
        Collection collection = collectionPersistencePort.save(Collection.create(
                command.userId(), command.title(), command.description(), visibility(command.visibility()),
                PinColor.fromNullable(command.pinColor()), OffsetDateTime.now()));
        return new CollectionResult(CollectionOwners.me(userQueryUseCase, command.userId()), true, summary(collection));
    }

    private static Visibility visibility(String raw) {
        if (raw == null) {
            return DEFAULT_VISIBILITY;
        }
        try {
            return Visibility.valueOf(raw);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(CollectionErrorCode.INVALID_VISIBILITY);
        }
    }

    /** 방금 만든 컬렉션은 장소가 없어 표지도 없습니다. */
    private static CollectionSummary summary(Collection c) {
        return new CollectionSummary(c.getPublicId(), c.getTitle(), c.getDescription(), null,
                c.getVisibility(), c.getPinColor().name(), c.getPlaceCount(), c.getPrice(), c.isListed(), c.getPinIcon());
    }
}
