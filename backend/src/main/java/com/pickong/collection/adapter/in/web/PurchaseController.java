package com.pickong.collection.adapter.in.web;

import com.pickong.collection.adapter.in.web.response.PurchaseResponse;
import com.pickong.collection.adapter.in.web.response.PurchaseSnapshotResponse;
import com.pickong.collection.application.port.in.PurchaseQueryUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me/purchases")
public class PurchaseController {
    private final PurchaseQueryUseCase purchases;

    public PurchaseController(PurchaseQueryUseCase purchases) {
        this.purchases = purchases;
    }

    @GetMapping
    public List<PurchaseResponse> list(@CurrentUser LoginUser user) {
        return purchases.myPurchases(user.userId()).stream().map(PurchaseResponse::from).toList();
    }

    @GetMapping("/{purchaseId}")
    public PurchaseResponse detail(@CurrentUser LoginUser user, @PathVariable String purchaseId) {
        return PurchaseResponse.from(purchases.getPurchase(user.userId(), id(purchaseId)));
    }

    @GetMapping("/{purchaseId}/snapshot")
    public PurchaseSnapshotResponse snapshot(@CurrentUser LoginUser user, @PathVariable String purchaseId) {
        return PurchaseSnapshotResponse.from(purchases.snapshot(user.userId(), id(purchaseId)));
    }

    @PostMapping("/{purchaseId}/snapshot/open")
    public PurchaseSnapshotResponse open(@CurrentUser LoginUser user, @PathVariable String purchaseId) {
        return PurchaseSnapshotResponse.from(purchases.openSnapshot(user.userId(), id(purchaseId)));
    }

    private static long id(String raw) {
        try {
            long id = Long.parseLong(raw);
            if (id > 0 && Long.toString(id).equals(raw)) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // 숫자가 아닌 경로는 공통 입력 오류로 응답합니다.
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
