package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.CollectionDetailResult;
import com.pickong.collection.application.dto.UserCollectionsResult;

/**
 * 컬렉션 조회 유스케이스.
 * (blueprint 3장: GET /collections → myCollections, GET /collections/{collectionId} → getDetail,
 * GET /users/{username}/collections → collectionsOf. 판매 버전은 CollectionVersionQueryUseCase)
 */
public interface CollectionQueryUseCase {

    /**
     * 컬렉션 상세. 비로그인도 부를 수 있습니다 (viewerId null → 전체 공개만).
     * 어디까지 보여 줄지는 CollectionAccessPolicy가 정합니다: 소유자는 전체, 유료이고 구매하지 않았으면 앞 2곳만.
     * 장소는 #283 표지와 같은 기준으로, 삭제된 장소와 남이 직접 추가한 비공개 장소를 뺍니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 COLLECTION_NOT_FOUND — 없거나(형식이 틀린 id 포함) 삭제됐거나,
     *         소유자가 정상 회원이 아니거나, 공개 범위 밖 · 차단 사이 · 관리자 숨김(소유자 제외)일 때
     */
    CollectionDetailResult getDetail(Long viewerId, String collectionId);

    /**
     * 내가 만든 컬렉션. 공개 범위와 관계없이 모두 내가 정한 순서(#584)이고, 삭제 · 관리자 숨김 컬렉션은 뺍니다
     * (내 프로필의 컬렉션 탭과 같은 목록).
     */
    UserCollectionsResult myCollections(Long userId);

    /**
     * 프로필의 컬렉션 탭. 본인은 공개 범위와 관계없이 모두, 다른 회원은 공개 범위가 허용하는 것만 소유자가 정한 순서(#584)로 돌려줍니다.
     * 삭제 · 관리자 숨김 컬렉션은 본인에게도 보이지 않습니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 USER_NOT_FOUND — 없거나 정상(ACTIVE) 회원이 아닐 때 (프로필 조회와 같은 기준)
     */
    UserCollectionsResult collectionsOf(Long viewerId, String username);
}
