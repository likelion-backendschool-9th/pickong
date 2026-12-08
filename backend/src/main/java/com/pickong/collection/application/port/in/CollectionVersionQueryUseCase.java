package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.CollectionVersionSummary;
import com.pickong.collection.domain.model.CollectionVersion;
import java.util.List;

/**
 * 판매 버전(구매 시점 스냅샷) 조회 (#290 · #291). 소유자 전용입니다.
 * 구매자는 자기가 산 버전을 /me/purchases/{purchaseId}/snapshot으로 봅니다.
 * 버전은 구매가 승인될 때만 생기므로(CollectionVersionService) 판매된 적 없는 컬렉션은 빈 목록입니다.
 */
public interface CollectionVersionQueryUseCase {

    /**
     * 판매 버전 목록. 최신 버전(번호 큰 것)부터입니다. 지금 무료여도 예전에 판 버전은 보여 줍니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 COLLECTION_NOT_FOUND — 없음 · 삭제 · 형식이 틀린 id · 볼 수 없음,
     *         403 COLLECTION_VERSIONS_OWNER_ONLY — 볼 수 있지만 내 것이 아님
     */
    List<CollectionVersionSummary> versions(long userId, String collectionId);

    /**
     * 판매 버전 상세. 구매 당시 제목 · 설명 · 핀과 장소(이름 · 주소 · 좌표 · 카테고리 · 전화 · 설명 · 영업시간)를 순서대로 돌려줍니다.
     *
     * @throws com.pickong.common.error.BusinessException 목록과 같은 오류와 404 COLLECTION_VERSION_NOT_FOUND — 없는 번호 · 형식이 틀린 번호
     */
    CollectionVersion version(long userId, String collectionId, String versionNo);
}
