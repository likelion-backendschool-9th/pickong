package com.pickong.collection.application.dto;

import com.pickong.user.application.dto.UserSummary;
import java.util.List;

/**
 * 컬렉션 상세 (GET /collections/{collectionId}).
 *
 * @param mine             보는 사람이 소유자인지
 * @param places           보여 줄 장소. 잠긴 유료 컬렉션이면 앞 2곳만
 * @param lockedPlaceCount  잠겨서 보여 주지 않은 장소 수 (잠기지 않았으면 0)
 * @param activePurchaseId 보는 사람의 ACTIVE 구매 ID. 없거나 비로그인이면 null
 * @param canPurchase      현재 요청 사용자가 구매 버튼을 받을 수 있는지. 판매 상태와 다릅니다.
 */
public record CollectionDetailResult(
        UserSummary owner,
        boolean mine,
        CollectionSummary collection,
        List<CollectionPlaceItem> places,
        int lockedPlaceCount,
        Long activePurchaseId,
        boolean canPurchase,
        Integer myRating) {
}
