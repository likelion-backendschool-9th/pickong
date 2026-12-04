package com.pickong.collection.application.policy;

import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.common.domain.Visibility;
import com.pickong.creator.application.dto.SellerEligibility;

/**
 * 상세 조회의 구매 버튼 판정. 결제 준비와 같은 판매 조건을 보되, 행을 잠그거나 구매를 만들지 않습니다.
 * {@code saleStatus}는 컬렉션 판매 상태이고, 이 결과는 현재 요청 사용자에게만 해당합니다.
 */
public final class PurchaseAvailability {
    private PurchaseAvailability() {
    }

    public static boolean canPurchase(Long viewerId, boolean owner, boolean alreadyPurchased, boolean buyerActive,
            CollectionSummary collection, boolean hidden, SellerEligibility seller) {
        if (viewerId == null || viewerId <= 0 || owner || alreadyPurchased || !buyerActive) {
            return false;
        }
        if (collection == null || hidden || collection.visibility() != Visibility.PUBLIC
                || collection.saleStatus() != CollectionSaleStatus.ON_SALE) {
            return false;
        }
        Integer price = collection.price();
        if (price == null || price < 500 || price > 50_000 || price % 100 != 0) {
            return false;
        }
        return seller != null && seller.canSell() && seller.feeRate() != null;
    }
}
