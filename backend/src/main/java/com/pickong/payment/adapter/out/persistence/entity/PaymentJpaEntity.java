package com.pickong.payment.adapter.out.persistence.entity;

import com.pickong.payment.domain.model.Payment;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.payment.domain.vo.PaymentStatus;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * payments 테이블 JPA 엔티티.
 * 결제 이력을 저장한다.
 * target_id는 여러 테이블을 가리키므로 FK를 걸지 않는다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "payments")
public class PaymentJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 멱등 키. 64자 이하. OrderId VO. */
    @Column(name = "order_id", nullable = false, unique = true, length = 64)
    private String orderId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 결제 목적. 값 목록: COLLECTION 등 */
    @Column(name = "purpose", nullable = false, length = 30)
    private String purpose;

    /** FK 없음 (다른 테이블 참조). */
    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "amount", nullable = false)
    private int amount;

    /** 결제 상태. 값 목록: READY, APPROVING, APPROVED, FAILED */
    @Column(name = "status", nullable = false, length = 20)
    private String status;

    /** PG 승인 키. APPROVING으로 바꿀 때 저장하고, APPROVED에서도 유지합니다. */
    @Column(name = "payment_key")
    private String paymentKey;

    @Column(name = "method")
    private String method;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @Column(name = "failed_code")
    private String failedCode;

    @Column(name = "failed_message")
    private String failedMessage;

    /** PG 원본 응답. JSONB → String 저장. */
    @Column(name = "pg_raw_response", columnDefinition = "TEXT")
    private String pgRawResponse;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static PaymentJpaEntity from(Payment payment) {
        PaymentJpaEntity entity = new PaymentJpaEntity();
        entity.id = payment.getId();
        entity.apply(payment);
        return entity;
    }

    public void apply(Payment payment) {
        this.orderId = payment.getOrderId();
        this.userId = payment.getUserId();
        this.purpose = payment.getPurpose().name();
        this.targetId = payment.getTargetId();
        this.amount = payment.getAmount();
        this.status = payment.getStatus().name();
        this.paymentKey = payment.getPaymentKey();
        this.method = payment.getMethod();
        this.approvedAt = payment.getApprovedAt();
        this.failedCode = payment.getFailedCode();
        this.failedMessage = payment.getFailedMessage();
        this.pgRawResponse = payment.getPgRawResponse();
        this.createdAt = payment.getCreatedAt();
        this.updatedAt = payment.getUpdatedAt();
    }

    public Payment toDomain() {
        return Payment.builder()
                .id(id)
                .orderId(orderId)
                .userId(userId)
                .purpose(PaymentPurpose.valueOf(purpose))
                .targetId(targetId)
                .amount(amount)
                .status(PaymentStatus.valueOf(status))
                .paymentKey(paymentKey)
                .method(method)
                .approvedAt(approvedAt)
                .failedCode(failedCode)
                .failedMessage(failedMessage)
                .pgRawResponse(pgRawResponse)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .build();
    }
}
