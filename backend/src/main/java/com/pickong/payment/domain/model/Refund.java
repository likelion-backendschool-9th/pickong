package com.pickong.payment.domain.model;

import com.pickong.payment.domain.vo.RefundStatus;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 환불 애그리거트. 관리자 처리 및 PG 취소와 별도로 회원의 환불 신청을 보존합니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Refund {
    private Long id;
    private Long paymentId;
    private String reason;
    private String detail;
    private String rejectReason;
    private RefundStatus status;
    private Long requestedBy;
    private Long handledBy;
    private String pgCancelKey;
    private OffsetDateTime processedAt;
    private OffsetDateTime completedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public static Refund request(long paymentId, long buyerId, String reason, String detail, OffsetDateTime requestedAt) {
        return Refund.builder()
                .paymentId(paymentId)
                .requestedBy(buyerId)
                .reason(reason)
                .detail(detail)
                .status(RefundStatus.REQUESTED)
                .createdAt(requestedAt)
                .updatedAt(requestedAt)
                .build();
    }

    public Refund begin(long adminId, OffsetDateTime now) {
        return copy(RefundStatus.PROCESSING, adminId, null, null, now, null, now);
    }

    public Refund reject(long adminId, String reason, OffsetDateTime now) {
        return copy(RefundStatus.REJECTED, adminId, reason, null, now, null, now);
    }

    public Refund claimAgain(OffsetDateTime now) {
        return copy(RefundStatus.PROCESSING, handledBy, null, null, processedAt, null, nextUpdate(now));
    }

    public Refund uncertain(OffsetDateTime now) {
        return copy(RefundStatus.CANCEL_UNKNOWN, handledBy, null, null, processedAt, null, nextUpdate(now));
    }

    public Refund complete(String cancelKey, OffsetDateTime now) {
        return copy(RefundStatus.COMPLETED, handledBy, null, cancelKey, processedAt == null ? now : processedAt,
                now, nextUpdate(now));
    }

    private OffsetDateTime nextUpdate(OffsetDateTime now) {
        return now.isAfter(updatedAt) ? now : updatedAt.plusNanos(1_000);
    }

    private Refund copy(RefundStatus next, Long adminId, String rejectReason, String cancelKey,
            OffsetDateTime processedAt, OffsetDateTime completedAt, OffsetDateTime updatedAt) {
        return new Refund(id, paymentId, reason, detail, rejectReason, next, requestedBy, adminId, cancelKey,
                processedAt, completedAt, createdAt, updatedAt);
    }
}
