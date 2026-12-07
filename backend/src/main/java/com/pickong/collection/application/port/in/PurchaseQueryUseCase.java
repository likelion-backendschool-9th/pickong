package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.PurchaseHistoryItem;
import com.pickong.collection.application.dto.PurchaseSnapshot;
import java.util.List;

public interface PurchaseQueryUseCase {
    List<PurchaseHistoryItem> myPurchases(long userId);

    PurchaseHistoryItem getPurchase(long userId, long purchaseId);

    /** 상태를 바꾸지 않습니다. */
    PurchaseSnapshot snapshot(long userId, long purchaseId);

    /** 최초 열람 시각이 없으면 한 번만 기록하고 스냅샷을 반환합니다. */
    PurchaseSnapshot openSnapshot(long userId, long purchaseId);
}
