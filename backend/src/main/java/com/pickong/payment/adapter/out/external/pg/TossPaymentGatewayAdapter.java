package com.pickong.payment.adapter.out.external.pg;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.pickong.payment.application.port.out.GatewayApproval;
import com.pickong.payment.application.port.out.GatewayCancellation;
import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * 토스페이먼츠 코어 API. 시크릿 키는 RestClient 기본 헤더에만 있고, 예외 메시지와 로그에는 넣지 않습니다.
 * 성공 응답의 주문번호·결제 키·금액이 요청과 다르면 그 값을 그대로 돌려 호출자가 보상 취소하게 합니다.
 */
public class TossPaymentGatewayAdapter implements PaymentGatewayPort {
    static final String CANCEL_REASON_LIMIT = "결제 처리에 실패해 결제를 취소합니다.";
    private static final String ALREADY_PROCESSED = "ALREADY_PROCESSED_PAYMENT";
    private static final String IDEMPOTENT_REQUEST_PROCESSING = "IDEMPOTENT_REQUEST_PROCESSING";
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private final RestClient client;
    private final JsonMapper json;

    public TossPaymentGatewayAdapter(RestClient client, JsonMapper json) {
        this.client = client;
        this.json = json;
    }

    @Override
    public GatewayApproval approve(String orderId, String paymentKey, int amount) {
        TossCall call = post("/v1/payments/confirm", "approve-" + orderId, Map.of(
                "paymentKey", paymentKey,
                "orderId", orderId,
                "amount", amount));
        if (call instanceof TossCall.Unreachable) {
            return GatewayApproval.unknown();
        }
        if (call instanceof TossCall.Error error) {
            if (error.status() == 429 || error.status() >= 500 || ALREADY_PROCESSED.equals(error.code())
                    || IDEMPOTENT_REQUEST_PROCESSING.equals(error.code())) {
                return GatewayApproval.unknown();
            }
            return GatewayApproval.rejected(error.code(), error.message());
        }
        JsonNode body = ((TossCall.Ok) call).body();
        if (!"DONE".equals(text(body, "status"))) {
            return GatewayApproval.unknown();
        }
        ParsedPayment payment = parse(body);
        if (payment == null || payment.approvedAt() == null) {
            return GatewayApproval.unknown();
        }
        return GatewayApproval.succeeded(payment.paymentKey(), payment.orderId(), payment.amount(), payment.approvedAt(),
                payment.method());
    }

    @Override
    public GatewayCancellation cancel(String paymentKey, String orderId, int amount, String reason) {
        String cancelReason = reason == null || reason.isBlank() ? CANCEL_REASON_LIMIT : limit(reason, 200);
        GatewayInquiry result = paymentResult(post("/v1/payments/{paymentKey}/cancel", "compensate-" + orderId,
                Map.of("cancelReason", cancelReason), paymentKey));
        if (result.failureCode() != null) {
            return GatewayCancellation.unknown(result.failureCode());
        }
        if (!result.isFullCancellation() || !paymentKey.equals(result.paymentKey())
                || !orderId.equals(result.orderId()) || !Integer.valueOf(amount).equals(result.amount())) {
            return GatewayCancellation.unknown("TOSS_CANCEL_NOT_CONFIRMED");
        }
        return GatewayCancellation.succeeded();
    }

    @Override
    public GatewayInquiry cancelRefund(String paymentKey, int originalAmount, long refundId) {
        // 조회 직후 부분 취소가 들어와도 남은 잔액만 취소되지 않도록 원결제 금액을 명시합니다.
        return paymentResult(post("/v1/payments/{paymentKey}/cancel", "refund-" + refundId,
                Map.of("cancelReason", "관리자 환불 승인", "cancelAmount", originalAmount), paymentKey));
    }

    @Override
    public GatewayInquiry inquireByPaymentKey(String paymentKey) {
        return inquire("/v1/payments/{paymentKey}", paymentKey);
    }

    @Override
    public GatewayInquiry inquireByOrderId(String orderId) {
        return inquire("/v1/payments/orders/{orderId}", orderId);
    }

    private GatewayInquiry inquire(String path, String id) {
        return paymentResult(get(path, id));
    }

    private GatewayInquiry paymentResult(TossCall call) {
        if (!(call instanceof TossCall.Ok ok)) {
            return GatewayInquiry.unknown(call instanceof TossCall.Error error ? error.code() : "TOSS_UNREACHABLE");
        }
        ParsedPayment payment = parse(ok.body());
        if (payment == null) {
            return GatewayInquiry.unknown("TOSS_RESPONSE_INVALID");
        }
        return new GatewayInquiry(true, payment.status(), payment.paymentKey(), payment.orderId(), payment.amount(),
                payment.balanceAmount(), payment.approvedAt(), payment.method(), null,
                "CANCELED".equals(payment.status()) ? text(ok.body(), "lastTransactionKey") : null);
    }

    private TossCall post(String path, String idempotencyKey, Map<String, Object> body, Object... uriVariables) {
        try {
            String raw = client.post().uri(path, uriVariables).header(IDEMPOTENCY_KEY, idempotencyKey)
                    .body(body).retrieve().body(String.class);
            return read(raw);
        } catch (RestClientResponseException exception) {
            return error(exception);
        } catch (RestClientException exception) {
            return new TossCall.Unreachable();
        }
    }

    private TossCall get(String path, Object uriVariable) {
        try {
            String raw = client.get().uri(path, uriVariable).retrieve().body(String.class);
            return read(raw);
        } catch (RestClientResponseException exception) {
            return error(exception);
        } catch (RestClientException exception) {
            return new TossCall.Unreachable();
        }
    }

    private TossCall read(String raw) {
        if (raw == null || raw.isBlank()) {
            return new TossCall.Unreachable();
        }
        try {
            return new TossCall.Ok(json.readTree(raw));
        } catch (Exception exception) {
            return new TossCall.Unreachable();
        }
    }

    private TossCall.Error error(RestClientResponseException exception) {
        String code = "TOSS_REJECTED";
        String message = "토스페이먼츠 요청이 거절됐습니다.";
        try {
            JsonNode body = json.readTree(exception.getResponseBodyAsString());
            if (body.hasNonNull("code")) {
                code = limit(body.get("code").asText(), 255);
            }
            if (body.hasNonNull("message")) {
                message = limit(body.get("message").asText(), 200);
            }
        } catch (Exception ignored) {
            // 본문이 JSON이 아니면 키나 원문을 메시지에 넣지 않습니다.
        }
        return new TossCall.Error(exception.getStatusCode().value(), code, message);
    }

    private ParsedPayment parse(JsonNode body) {
        if (body == null || !body.hasNonNull("status") || !body.path("totalAmount").isIntegralNumber()) {
            return null;
        }
        OffsetDateTime approvedAt = null;
        if (body.hasNonNull("approvedAt")) {
            try {
                approvedAt = OffsetDateTime.parse(body.get("approvedAt").asText());
            } catch (DateTimeParseException exception) {
                return null;
            }
        }
        Integer balance = body.path("balanceAmount").isIntegralNumber() ? body.get("balanceAmount").intValue() : null;
        return new ParsedPayment(text(body, "status"), text(body, "paymentKey"), text(body, "orderId"),
                body.get("totalAmount").intValue(), balance, approvedAt, text(body, "method"));
    }

    private static String text(JsonNode body, String field) {
        return body.hasNonNull(field) ? body.get(field).asText() : null;
    }

    private static String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private sealed interface TossCall {
        record Ok(JsonNode body) implements TossCall {
        }

        record Error(int status, String code, String message) implements TossCall {
        }

        record Unreachable() implements TossCall {
        }
    }

    private record ParsedPayment(String status, String paymentKey, String orderId, int amount, Integer balanceAmount,
            OffsetDateTime approvedAt, String method) {
    }
}
