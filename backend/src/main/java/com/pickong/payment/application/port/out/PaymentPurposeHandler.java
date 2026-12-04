package com.pickong.payment.application.port.out;

import com.pickong.payment.domain.vo.PaymentPurpose;
import java.time.OffsetDateTime;

/**
 * 결제 목적별 처리. 결제 모듈은 이 인터페이스 목록에서 {@link #purpose()}가 같은 처리기를 찾는다.
 * <p>컬렉션 저장소나 서비스를 직접 호출하지 않는다. 구현은 목적 모듈이 둔다.
 * <p>{@link #prepare}와 {@link #onApproved}는 호출자가 연 트랜잭션 안에서 실행된다.
 * PG 통신은 이 트랜잭션 밖에서 한다.
 */
public interface PaymentPurposeHandler {

    PaymentPurpose purpose();

    /** 판매 가능 여부와 서버 금액, 주문명을 확인한다. */
    Preparation prepare(long userId, long targetId);

    /** 결제 APPROVED와 같은 트랜잭션에서 목적별 권한을 부여한다. */
    void onApproved(PaidOrder paidOrder);

    /** 환불 완료와 같은 트랜잭션에서 목적별 후속 처리를 한다. */
    void onRefunded(long paymentId);

    /**
     * 승인된 결제 중 권한 부여에 필요한 값. PG 응답은 포함하지 않는다.
     * <p>blueprint는 {@code PaidOrder}의 필드를 정의하지 않아, {@code payments}에 있는 식별 값과 금액만 둔다.
     */
    record PaidOrder(
            long paymentId,
            String orderId,
            long userId,
            PaymentPurpose purpose,
            long targetId,
            int amount,
            OffsetDateTime approvedAt) {
    }

    /** 준비 단계에서 목적 모듈이 확정하는 금액과 주문명. 주문 번호는 결제 모듈이 만든다. */
    record Preparation(int amount, String orderName) {
    }
}
