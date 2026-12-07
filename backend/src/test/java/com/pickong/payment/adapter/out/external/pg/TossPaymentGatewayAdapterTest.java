package com.pickong.payment.adapter.out.external.pg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import tools.jackson.databind.json.JsonMapper;
import com.pickong.payment.application.port.out.GatewayOutcome;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TossPaymentGatewayAdapterTest {

    private static final String SECRET = "test_sk_unit_fixture";
    private static final String BASIC = "Basic " + Base64.getEncoder().encodeToString((SECRET + ":").getBytes(StandardCharsets.UTF_8));

    private MockRestServiceServer server;
    private TossPaymentGatewayAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.baseUrl("https://api.tosspayments.com")
                .defaultHeader(HttpHeaders.AUTHORIZATION, BASIC)
                .build();
        adapter = new TossPaymentGatewayAdapter(client, JsonMapper.builder().build());
    }

    @Test
    void approvesWhenTossReturnsDone() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, BASIC))
                .andExpect(header("Idempotency-Key", "approve-order-1"))
                .andRespond(withSuccess("""
                        {"status":"DONE","paymentKey":"pay","orderId":"order-1","totalAmount":500,
                        "approvedAt":"2026-12-04T12:00:00+09:00","method":"카드"}
                        """, MediaType.APPLICATION_JSON));

        var approval = adapter.approve("order-1", "pay", 500);

        assertThat(approval.outcome()).isEqualTo(GatewayOutcome.SUCCEEDED);
        assertThat(approval.orderId()).isEqualTo("order-1");
        assertThat(approval.amount()).isEqualTo(500);
        assertThat(approval.paymentKey()).isEqualTo("pay");
        assertThat(approval.failureMessage()).isNull();
    }

    @Test
    void rejectsACardDeclineWithoutTheSecret() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"REJECT_CARD_COMPANY\",\"message\":\"카드사가 거절했습니다.\"}"));

        var approval = adapter.approve("order-1", "pay", 500);

        assertThat(approval.outcome()).isEqualTo(GatewayOutcome.REJECTED);
        assertThat(approval.failureCode()).isEqualTo("REJECT_CARD_COMPANY");
        assertThat(approval.failureMessage()).doesNotContain(SECRET).doesNotContain("Basic");
    }

    @Test
    void treatsTimeoutAndAlreadyProcessedAsUnknown() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andRespond(withException(new SocketTimeoutException("timed out")));
        assertThat(adapter.approve("order-1", "pay", 500).outcome()).isEqualTo(GatewayOutcome.UNKNOWN);

        server.reset();
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andRespond(withStatus(HttpStatus.CONFLICT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"ALREADY_PROCESSED_PAYMENT\",\"message\":\"이미 처리된 결제입니다.\"}"));
        assertThat(adapter.approve("order-1", "pay", 500).outcome()).isEqualTo(GatewayOutcome.UNKNOWN);
    }

    @Test
    void returnsTheGatewayOrderWhenItDiffers() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andRespond(withSuccess("""
                        {"status":"DONE","paymentKey":"pay","orderId":"other","totalAmount":900,
                        "approvedAt":"2026-12-04T12:00:00Z","method":"카드"}
                        """, MediaType.APPLICATION_JSON));

        var approval = adapter.approve("order-1", "pay", 500);

        assertThat(approval.outcome()).isEqualTo(GatewayOutcome.SUCCEEDED);
        assertThat(approval.orderId()).isEqualTo("other");
        assertThat(approval.amount()).isEqualTo(900);
    }

    @Test
    void treatsAnUnreadableSuccessBodyAsUnknown() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));
        assertThat(adapter.approve("order-1", "pay", 500).outcome()).isEqualTo(GatewayOutcome.UNKNOWN);
    }

    @Test
    void readsAPaymentByKeyAndByOrderId() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/pay"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"status":"IN_PROGRESS","paymentKey":"pay","orderId":"order-1","totalAmount":500}
                        """, MediaType.APPLICATION_JSON));
        var byKey = adapter.inquireByPaymentKey("pay");
        assertThat(byKey.found()).isTrue();
        assertThat(TossPaymentDecision.of(byKey.tossStatus())).isEqualTo(TossPaymentDecision.APPROVING);

        server.reset();
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/orders/order-1"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThat(adapter.inquireByOrderId("order-1").found()).isFalse();
    }

    @Test
    void confirmsAFullCancelAndDoesNotTreatAPartialCancelAsSuccess() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/pay/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "compensate-order-1"))
                .andRespond(withSuccess("""
                        {"status":"CANCELED","paymentKey":"pay","orderId":"order-1","totalAmount":500,"balanceAmount":0}
                        """, MediaType.APPLICATION_JSON));
        assertThat(adapter.cancel("pay", "order-1", 500, "GRANT_FAILED").outcome()).isEqualTo(GatewayOutcome.SUCCEEDED);

        server.reset();
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/pay/cancel"))
                .andRespond(withSuccess("""
                        {"status":"PARTIAL_CANCELED","paymentKey":"pay","orderId":"order-1","totalAmount":500,"balanceAmount":200}
                        """, MediaType.APPLICATION_JSON));
        assertThat(adapter.cancel("pay", "order-1", 500, "GRANT_FAILED").outcome()).isEqualTo(GatewayOutcome.UNKNOWN);
    }

    @Test
    void treatsACancelTimeoutAsUnknown() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/pay/cancel"))
                .andRespond(withException(new SocketTimeoutException("timed out")));
        assertThat(adapter.cancel("pay", "order-1", 500, "GRANT_FAILED").outcome()).isEqualTo(GatewayOutcome.UNKNOWN);
    }

    @Test
    void reusesTheCompensationKeyAfterAnUncertainResponse() {
        server.expect(ExpectedCount.twice(),
                        requestTo("https://api.tosspayments.com/v1/payments/pay/cancel"))
                .andExpect(header("Idempotency-Key", "compensate-order-1"))
                .andRespond(withException(new java.io.IOException("timeout")));

        adapter.cancel("pay", "order-1", 500, "GRANT_FAILED");
        adapter.cancel("pay", "order-1", 500, "GRANT_FAILED");

        server.verify();
    }

    @Test
    void refundsWithTheOriginalAmountAndTheSameRefundKeyAfterTimeout() {
        String url = "https://api.tosspayments.com/v1/payments/pay/cancel";
        server.expect(requestTo(url))
                .andExpect(header("Idempotency-Key", "refund-42"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath("$.cancelAmount").value(500))
                .andRespond(withException(new SocketTimeoutException("timed out")));
        server.expect(requestTo(url))
                .andExpect(header("Idempotency-Key", "refund-42"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath("$.cancelAmount").value(500))
                .andRespond(withSuccess("""
                        {"status":"CANCELED","paymentKey":"pay","orderId":"order-1","totalAmount":500,
                         "balanceAmount":0,"lastTransactionKey":"txn-refund"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(adapter.cancelRefund("pay", 500, 42).found()).isFalse();
        var confirmed = adapter.cancelRefund("pay", 500, 42);
        assertThat(confirmed.isFullCancellation()).isTrue();
        assertThat(confirmed.cancelKey()).isEqualTo("txn-refund");
        server.verify();
    }

    @Test
    void keepsApprovalUnknownWhileTossIsProcessingTheSameIdempotencyKey() {
        server.expect(requestTo("https://api.tosspayments.com/v1/payments/confirm"))
                .andExpect(header("Idempotency-Key", "approve-order-1"))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"IDEMPOTENT_REQUEST_PROCESSING\"}"));

        assertThat(adapter.approve("order-1", "pay", 500).outcome()).isEqualTo(GatewayOutcome.UNKNOWN);
        server.verify();
    }

    @Test
    void rejectsALiveKeyOutsideProductionAndAWidgetKey() {
        Environment local = org.mockito.Mockito.mock(Environment.class);
        org.mockito.Mockito.when(local.getActiveProfiles()).thenReturn(new String[0]);
        assertThatThrownBy(() -> TossKeyPolicy.requireUsable("live_sk_unit", local))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("live_sk_unit");
        assertThatThrownBy(() -> TossKeyPolicy.requireUsable("test_gsk_unit", local))
                .isInstanceOf(IllegalStateException.class);

        Environment production = org.mockito.Mockito.mock(Environment.class);
        org.mockito.Mockito.when(production.getActiveProfiles()).thenReturn(new String[] {"prod"});
        assertThatThrownBy(() -> TossKeyPolicy.requireUsable("test_sk_unit", production))
                .isInstanceOf(IllegalStateException.class);
        TossKeyPolicy.requireUsable("test_sk_unit", local);
        TossKeyPolicy.requireUsable("live_sk_unit", production);
    }
}
