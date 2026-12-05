package com.pickong.payment.domain.model;

import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 결제 애그리거트. READY → APPROVING → APPROVED | FAILED.
 * <p>orderId는 멱등 키(64자 이하), targetId는 purpose에 따라 다른 테이블을 가리킵니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Payment {
    public static final String GRANT_FAILED = "GRANT_FAILED";
    public static final String PG_RESPONSE_MISMATCH = "PG_RESPONSE_MISMATCH";

    private Long id;
    private String orderId;
    private Long userId;
    private PaymentPurpose purpose;
    private Long targetId;
    private int amount;
    private PaymentStatus status;
    private String paymentKey;
    private String method;
    private OffsetDateTime approvedAt;
    private String failedCode;
    private String failedMessage;
    private String pgRawResponse;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public static Payment ready(String orderId, long userId, PaymentPurpose purpose, long targetId, int amount,
            OffsetDateTime now) {
        return Payment.builder()
                .orderId(orderId)
                .userId(userId)
                .purpose(purpose)
                .targetId(targetId)
                .amount(amount)
                .status(PaymentStatus.READY)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    public Payment approving(OffsetDateTime now) {
        return approving(paymentKey, now);
    }

    /** PG 호출 전에 결제 키를 남깁니다. 승인 중에는 다른 키로 바꾸지 않습니다. */
    public Payment approving(String key, OffsetDateTime now) {
        if (status != PaymentStatus.READY) {
            throw new IllegalStateException("READY 결제만 승인을 시작할 수 있습니다.");
        }
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("승인 시작에는 결제 키가 필요합니다.");
        }
        return copy(PaymentStatus.APPROVING, key, method, approvedAt, failedCode, failedMessage, now);
    }

    public Payment approved(String key, String approvedMethod, OffsetDateTime approvedAt, OffsetDateTime now) {
        if (status != PaymentStatus.APPROVING) {
            throw new IllegalStateException("APPROVING 결제만 승인 완료할 수 있습니다.");
        }
        return copy(PaymentStatus.APPROVED, key, approvedMethod, approvedAt, null, null, now);
    }

    public boolean matchesGatewayPayment(String gatewayOrderId, String gatewayKey, Integer gatewayAmount) {
        return orderId.equals(gatewayOrderId) && paymentKey != null && paymentKey.equals(gatewayKey)
                && gatewayAmount != null && amount == gatewayAmount;
    }

    public boolean hasPendingCompensation() {
        return status == PaymentStatus.APPROVING
                && (GRANT_FAILED.equals(failedCode) || PG_RESPONSE_MISMATCH.equals(failedCode));
    }

    /** 상태는 유지하고 조회 불일치를 남깁니다. 구매 권한은 바꾸지 않습니다. */
    public Payment note(String code, String message, OffsetDateTime now) {
        return copy(status, paymentKey, method, approvedAt, code, message, now);
    }

    public Payment failed(String code, String message, OffsetDateTime now) {
        if (status == PaymentStatus.APPROVED) {
            throw new IllegalStateException("승인된 결제를 실패로 바꾸지 않습니다.");
        }
        return copy(PaymentStatus.FAILED, paymentKey, method, approvedAt, code, message, now);
    }

    private Payment copy(PaymentStatus next, String key, String approvedMethod, OffsetDateTime approvedAt,
            String code, String message, OffsetDateTime now) {
        return Payment.builder()
                .id(id)
                .orderId(orderId)
                .userId(userId)
                .purpose(purpose)
                .targetId(targetId)
                .amount(amount)
                .status(next)
                .paymentKey(key)
                .method(approvedMethod)
                .approvedAt(approvedAt)
                .failedCode(code)
                .failedMessage(message)
                .pgRawResponse(null)
                .createdAt(createdAt)
                .updatedAt(now)
                .build();
    }
}
