package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionVersionSummary;
import com.pickong.collection.application.port.in.CollectionVersionQueryUseCase;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.application.port.out.CollectionVersionPersistencePort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.policy.CollectionAccessPolicy;
import com.pickong.collection.domain.policy.CollectionAccessPolicy.AccessLevel;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.error.BusinessException;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 판매 버전 목록 · 상세 (#290 · #291). 소유자만 봅니다. */
@Service
@Transactional(readOnly = true)
public class CollectionVersionQueryService implements CollectionVersionQueryUseCase {

    private final CollectionQueryPort collectionQueryPort;
    private final CollectionVersionPersistencePort versions;
    // 남의 컬렉션이면 403(볼 수 있음)과 404(볼 수 없음)를 가르는 관계 판정 (수정 API와 같은 기준)
    private final RelationQueryUseCase relationQueryUseCase;

    public CollectionVersionQueryService(CollectionQueryPort collectionQueryPort,
            CollectionVersionPersistencePort versions, RelationQueryUseCase relationQueryUseCase) {
        this.collectionQueryPort = collectionQueryPort;
        this.versions = versions;
        this.relationQueryUseCase = relationQueryUseCase;
    }

    @Override
    public List<CollectionVersionSummary> versions(long userId, String collectionId) {
        return versions.findSummaries(ownedCollectionId(userId, collectionId));
    }

    @Override
    public CollectionVersion version(long userId, String collectionId, String versionNo) {
        long id = ownedCollectionId(userId, collectionId);
        return versions.findByVersionNo(id, parseVersionNo(versionNo))
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_VERSION_NOT_FOUND));
    }

    /**
     * 삭제되지 않았고 소유자가 정상 회원인 컬렉션의 내부 id. 관리자가 숨겼어도 소유자는 봅니다 (상세와 같음).
     * 남의 것이면 상세 조회 기준으로 볼 수 있을 때만 403, 볼 수 없으면 있다는 사실을 숨기려 404입니다.
     */
    private long ownedCollectionId(long userId, String collectionId) {
        CollectionDetailSource source = collectionQueryPort.findDetail(CollectionInputs.publicId(collectionId), userId)
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
        long ownerId = source.owner().id();
        if (ownerId == userId) {
            return source.id();
        }
        ViewerRelation relation = relationQueryUseCase.relationOf(userId, ownerId);
        AccessLevel access = CollectionAccessPolicy.decide(source.visibility(), relation, source.hidden(),
                source.price());
        throw new BusinessException(access == AccessLevel.NONE
                ? CollectionErrorCode.COLLECTION_NOT_FOUND
                : CollectionErrorCode.COLLECTION_VERSIONS_OWNER_ONLY);
    }

    /** 경로의 버전 번호. 1 이상 정수의 표준 표기만 받고, 아니면 없는 버전과 같게 404입니다 (예: "01", "+1", "1.0"). */
    static int parseVersionNo(String raw) {
        try {
            int versionNo = Integer.parseInt(raw);
            if (versionNo > 0 && Integer.toString(versionNo).equals(raw)) {
                return versionNo;
            }
        } catch (NumberFormatException ignored) {
            // 아래에서 404
        }
        throw new BusinessException(CollectionErrorCode.COLLECTION_VERSION_NOT_FOUND);
    }
}
