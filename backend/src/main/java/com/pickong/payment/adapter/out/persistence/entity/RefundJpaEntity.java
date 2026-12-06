package com.pickong.payment.adapter.out.persistence.entity;

import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.RefundStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * refunds 테이블 JPA 엔티티.
 * 환불 이력을 저장한다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "refunds")
public class RefundJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "reason", nullable = false, length = 20)
    private String reason;

    @Column(name = "detail", nullable = false, length = 300)
    private String detail;

    @Column(name = "reject_reason", length = 300)
    private String rejectReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RefundStatus status;

    @Column(name = "requested_by", nullable = false)
    private Long requestedBy;

    @Column(name = "handled_by")
    private Long handledBy;

    /** PG가 제공한 취소 거래 식별자입니다. */
    @Column(name = "pg_cancel_key")
    private String pgCancelKey;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
    public void apply(Refund refund) {
        this.status = refund.getStatus();
        this.handledBy = refund.getHandledBy();
        this.rejectReason = refund.getRejectReason();
        this.pgCancelKey = refund.getPgCancelKey();
        this.processedAt = refund.getProcessedAt();
        this.completedAt = refund.getCompletedAt();
        this.updatedAt = refund.getUpdatedAt();
    }

    public Refund toDomain() {
        return Refund.builder()
                .id(id)
                .paymentId(paymentId)
                .reason(reason)
                .detail(detail)
                .rejectReason(rejectReason)
                .status(status)
                .requestedBy(requestedBy)
                .handledBy(handledBy)
                .pgCancelKey(pgCancelKey)
                .processedAt(processedAt)
                .completedAt(completedAt)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .build();
    }
}
