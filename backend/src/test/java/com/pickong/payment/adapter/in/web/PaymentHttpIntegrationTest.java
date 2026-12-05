package com.pickong.payment.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.common.security.LoginUser;
import com.pickong.payment.application.port.in.PaymentRecoveryUseCase;
import com.pickong.payment.application.port.in.PaymentUseCase;
import com.pickong.payment.application.port.out.GatewayApproval;
import com.pickong.payment.application.port.out.GatewayCancellation;
import com.pickong.payment.application.port.out.GatewayInquiry;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import com.pickong.payment.application.port.out.PaymentPersistencePort;
import com.pickong.payment.domain.PaymentErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.List;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest(properties = "pickong.payment.recovery.initial-delay-ms=3600000")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PaymentHttpIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PaymentRecoveryUseCase recovery;
    @Autowired
    PaymentUseCase payments;
    @Autowired
    PaymentPersistencePort paymentRows;

    @MockitoBean
    PaymentGatewayPort gateway;

    private long seller;
    private long buyer;
    private final List<Long> grades = new ArrayList<>();
    private final List<Long> admins = new ArrayList<>();

    @BeforeEach
    void setUp() {
        seller = user();
        buyer = user();
        when(gateway.approve(anyString(), anyString(), anyInt())).thenAnswer(invocation -> {
            String orderId = invocation.getArgument(0);
            String paymentKey = invocation.getArgument(1);
            assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
                    .isEqualTo("APPROVING");
            assertThat(jdbc.queryForObject("SELECT payment_key FROM payments WHERE order_id = ?", String.class, orderId))
                    .isEqualTo(paymentKey);
            return GatewayApproval.succeeded(paymentKey, orderId, invocation.getArgument(2),
                    OffsetDateTime.parse("2026-12-04T12:00:00Z"), "CARD");
        });
        when(gateway.cancel(anyString(), anyString(), anyInt(), anyString())).thenReturn(GatewayCancellation.succeeded());
    }

    @AfterEach
    void cleanup() {
        if (seller == 0) {
            return;
        }
        jdbc.update("DELETE FROM collection_purchases WHERE user_id IN (?, ?) OR seller_id IN (?, ?)", seller, buyer, seller, buyer);
        jdbc.update("DELETE FROM payments WHERE user_id IN (?, ?)", seller, buyer);
        jdbc.execute("ALTER TABLE collection_version_places DISABLE TRIGGER collection_immutable_version_places");
        jdbc.execute("ALTER TABLE collection_versions DISABLE TRIGGER collection_immutable_versions");
        try {
            jdbc.update("DELETE FROM collection_version_places WHERE version_id IN (SELECT id FROM collection_versions WHERE collection_id IN (SELECT id FROM collections WHERE owner_id IN (?, ?)))", seller, buyer);
            jdbc.update("DELETE FROM collection_versions WHERE collection_id IN (SELECT id FROM collections WHERE owner_id IN (?, ?))", seller, buyer);
        } finally {
            jdbc.execute("ALTER TABLE collection_version_places ENABLE TRIGGER collection_immutable_version_places");
            jdbc.execute("ALTER TABLE collection_versions ENABLE TRIGGER collection_immutable_versions");
        }
        List<Long> places = jdbc.queryForList("""
                SELECT place_id FROM collection_places WHERE collection_id IN (SELECT id FROM collections WHERE owner_id IN (?, ?))
                UNION SELECT place_id FROM saved_places WHERE user_id IN (?, ?)
                """, Long.class, seller, buyer, seller, buyer);
        jdbc.update("DELETE FROM collection_places WHERE collection_id IN (SELECT id FROM collections WHERE owner_id IN (?, ?))", seller, buyer);
        jdbc.update("DELETE FROM collections WHERE owner_id IN (?, ?)", seller, buyer);
        jdbc.update("DELETE FROM saved_places WHERE user_id IN (?, ?)", seller, buyer);
        places.forEach(id -> jdbc.update("DELETE FROM places WHERE id = ?", id));
        jdbc.update("DELETE FROM creators WHERE user_id IN (?, ?)", seller, buyer);
        jdbc.update("DELETE FROM creator_applications WHERE user_id IN (?, ?)", seller, buyer);
        grades.forEach(id -> jdbc.update("DELETE FROM creator_grades WHERE id = ?", id));
        admins.forEach(id -> jdbc.update("DELETE FROM admins WHERE id = ?", id));
        jdbc.update("DELETE FROM user_terms_agreements WHERE user_id IN (?, ?)", seller, buyer);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", seller, buyer);
    }

    @Test
    void approvesAPaymentAndGrantsThePurchase() throws Exception {
        approveCreator(seller, true);
        String collectionId = onSaleCollection(seller);
        String body = mvc.perform(post("/api/v1/payments/prepare").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"COLLECTION\",\"targetId\":\"" + collectionId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(500))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.purchaseId").value(nullValue()))
                .andExpect(jsonPath("$.targetId").value(collectionId))
                .andReturn().getResponse().getContentAsString();
        String orderId = JsonPath.read(body, "$.orderId");

        String approved = mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-key\",\"amount\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.paymentKey").value("pay-key"))
                .andReturn().getResponse().getContentAsString();
        String replay = mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-key\",\"amount\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andReturn().getResponse().getContentAsString();
        verify(gateway, times(1)).approve(anyString(), anyString(), anyInt());

        Long paymentId = jdbc.queryForObject("SELECT id FROM payments WHERE order_id = ?", Long.class, orderId);
        Long purchaseId = jdbc.queryForObject("SELECT id FROM collection_purchases WHERE payment_id = ?", Long.class, paymentId);
        assertThat(((Number) JsonPath.read(approved, "$.purchaseId")).longValue()).isEqualTo(purchaseId);
        assertThat(((Number) JsonPath.read(replay, "$.purchaseId")).longValue()).isEqualTo(purchaseId);
        assertThat(jdbc.queryForObject("""
                SELECT seller_id FROM collection_purchases WHERE payment_id = ?
                """, Long.class, paymentId)).isEqualTo(seller);
        assertThat(jdbc.queryForObject("SELECT collection_version_id FROM collection_purchases WHERE payment_id = ?",
                Long.class, paymentId)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT fee_rate FROM collection_purchases WHERE payment_id = ?",
                java.math.BigDecimal.class, paymentId)).isEqualByComparingTo("0.10");
        assertThat(jdbc.queryForObject("SELECT fee_amount FROM collection_purchases WHERE payment_id = ?",
                Integer.class, paymentId)).isEqualTo(50);
        assertThat(jdbc.queryForObject("SELECT pg_raw_response FROM payments WHERE id = ?", String.class, paymentId)).isNull();

        mvc.perform(get("/api/v1/me/payments").servletPath("/api/v1").with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderId").value(orderId));
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(seller))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-key\",\"amount\":500}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PAYMENT_OWNER_MISMATCH"));
    }

    @Test
    void rejectsPrepareAndDoesNotCreateAPurchaseWhenTheSaleIsNotAllowed() throws Exception {
        approveCreator(seller, true);
        String draft = collectionId(create(seller, "{\"title\":\"draft\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        mvc.perform(post("/api/v1/payments/prepare").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"COLLECTION\",\"targetId\":\"" + draft + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COLLECTION_NOT_ON_SALE"));

        jdbc.update("UPDATE creators SET grade_id = NULL WHERE user_id = ?", seller);
        String ungraded = onSaleCollection(seller);
        mvc.perform(post("/api/v1/payments/prepare").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"COLLECTION\",\"targetId\":\"" + ungraded + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CREATOR_FEE_RATE_UNAVAILABLE"));

        mvc.perform(post("/api/v1/payments/prepare").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(seller))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"COLLECTION\",\"targetId\":\"" + draft + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SELF_COLLECTION_PURCHASE"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE user_id = ?", Integer.class, buyer))
                .isZero();
    }

    @Test
    void rejectsAMismatchedAmountBeforeApprovalAndRollsBackAGrantFailure() throws Exception {
        approveCreator(seller, true);
        String collectionId = onSaleCollection(seller);
        String orderId = prepare(collectionId);
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-key\",\"amount\":900}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_AMOUNT_MISMATCH"));
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId)).isEqualTo("READY");
        verify(gateway, times(0)).approve(anyString(), anyString(), anyInt());

        long place = jdbc.queryForObject("""
                SELECT place_id FROM collection_places cp JOIN collections c ON c.id = cp.collection_id
                 WHERE c.public_id = ?::uuid ORDER BY cp.sort_order LIMIT 1
                """, Long.class, collectionId);
        jdbc.update("UPDATE places SET location = ST_GeogFromText('POINT EMPTY') WHERE id = ?", place);
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-key\",\"amount\":500}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COLLECTION_SNAPSHOT_LOCATION_INVALID"))
                .andExpect(jsonPath("$.purchaseId").doesNotExist());
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE user_id = ?", Integer.class, buyer))
                .isZero();
        verify(gateway, times(1)).cancel(anyString(), anyString(), anyInt(), anyString());
    }

    @Test
    void keepsTheFirstPaymentKeyWhenApprovalIsUnknown() throws Exception {
        doReturn(GatewayApproval.unknown()).when(gateway).approve(anyString(), anyString(), anyInt());
        approveCreator(seller, true);
        String orderId = prepare(onSaleCollection(seller));
        String first = "{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-first\",\"amount\":500}";
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON).content(first))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_RESULT_UNKNOWN"));
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId)).isEqualTo("APPROVING");
        assertThat(jdbc.queryForObject("SELECT payment_key FROM payments WHERE order_id = ?", String.class, orderId)).isEqualTo("pay-first");

        String second = "{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-second\",\"amount\":500}";
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON).content(second))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_IN_PROGRESS"));
        assertThat(jdbc.queryForObject("SELECT payment_key FROM payments WHERE order_id = ?", String.class, orderId)).isEqualTo("pay-first");
        verify(gateway, times(1)).approve(orderId, "pay-first", 500);
    }

    @Test
    void recoversAnApprovingPaymentFromASignedWebhookAndIgnoresABadSignature() throws Exception {
        doReturn(GatewayApproval.unknown()).when(gateway).approve(anyString(), anyString(), anyInt());
        approveCreator(seller, true);
        String orderId = prepare(onSaleCollection(seller));
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-first\",\"amount\":500}"))
                .andExpect(status().isConflict());

        byte[] body = ("{\"eventType\":\"PAYMENT_STATUS_CHANGED\",\"data\":{\"orderId\":\"" + orderId
                + "\",\"paymentKey\":\"pay-first\",\"status\":\"DONE\",\"totalAmount\":1}}").getBytes(StandardCharsets.UTF_8);
        mvc.perform(post("/api/v1/payments/toss/webhook").servletPath("/api/v1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
                .isEqualTo("APPROVING");

        doReturn(GatewayInquiry.found("DONE", "pay-first", orderId, 500, 500,
                OffsetDateTime.parse("2026-12-04T12:00:00Z"), "카드")).when(gateway).inquireByPaymentKey("pay-first");
        postWebhook(body).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
                .isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE user_id = ?", Integer.class, buyer))
                .isEqualTo(1);
        postWebhook(body).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE user_id = ?", Integer.class, buyer))
                .isEqualTo(1);
    }

    @Test
    void concurrentSignedWebhooksGrantOnePurchase() throws Exception {
        doReturn(GatewayApproval.unknown()).when(gateway).approve(anyString(), anyString(), anyInt());
        approveCreator(seller, true);
        String orderId = prepare(onSaleCollection(seller));
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-first\",\"amount\":500}"))
                .andExpect(status().isConflict());
        doReturn(GatewayInquiry.found("DONE", "pay-first", orderId, 500, 500,
                OffsetDateTime.parse("2026-12-04T12:00:00Z"), "카드")).when(gateway).inquireByPaymentKey("pay-first");
        byte[] body = ("{\"eventType\":\"PAYMENT_STATUS_CHANGED\",\"data\":{\"orderId\":\"" + orderId
                + "\",\"paymentKey\":\"pay-first\"}}").getBytes(StandardCharsets.UTF_8);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = pool.submit(() -> postWhenReleased(start, body));
            Future<?> second = pool.submit(() -> postWhenReleased(start, body));
            start.countDown();
            first.get();
            second.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
                .isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE user_id = ?", Integer.class, buyer))
                .isEqualTo(1);
        verify(gateway, never()).cancel(anyString(), anyString(), anyInt(), anyString());
    }

    @Test
    void recordsUncertainCompensationAfterRollbackAndRecoversTheNextOrder() throws Exception {
        approveCreator(seller, true);
        String collection = onSaleCollection(seller);
        String first = startPending(collection, "pay-first");
        String existing = approve(collection);
        String second = startPending(onSaleCollection(seller), "pay-second");
        inquiryDone(first, "pay-first");
        inquiryDone(second, "pay-second");
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(paymentRows.findByOrderId(first).orElseThrow().getStatus().name()).isEqualTo("APPROVING");
            return GatewayCancellation.unknown("TIMEOUT");
        }).when(gateway).cancel("pay-first", first, 500, "GRANT_FAILED");
        OffsetDateTime cutoff = OffsetDateTime.now().minusMinutes(2);
        agePayment(first, cutoff.minusMinutes(2));
        agePayment(second, cutoff.minusMinutes(1));
        assertThat(paymentRows.findApprovingOrderIds(cutoff, 1)).containsExactly(first);

        assertThat(recovery.recoverApproving()).isEqualTo(1);

        var unresolved = paymentRows.findByOrderId(first).orElseThrow();
        assertThat(unresolved.getStatus().name()).isEqualTo("APPROVING");
        assertThat(unresolved.getFailedCode()).isEqualTo("GRANT_FAILED");
        assertThat(unresolved.getFailedMessage()).isNotBlank();
        assertThat(unresolved.getUpdatedAt()).isAfter(cutoff);
        assertThat(paymentRows.findApprovingOrderIds(cutoff, 1)).isEmpty();
        assertThat(paymentRows.findByOrderId(second).orElseThrow().getStatus().name()).isEqualTo("APPROVED");
        assertThat(purchaseCount(first)).isZero();
        assertThat(purchaseCount(existing)).isEqualTo(1);
        assertThat(purchaseCount(second)).isEqualTo(1);

        recovery.recoverApproving();
        verify(gateway, times(1)).cancel("pay-first", first, 500, "GRANT_FAILED");
        verify(gateway, times(1)).inquireByPaymentKey("pay-second");
        clearInvocations(gateway);

        agePayment(first, cutoff.minusMinutes(2));
        recovery.recoverApproving();
        var retry = inOrder(gateway);
        retry.verify(gateway).inquireByPaymentKey("pay-first");
        retry.verify(gateway).cancel("pay-first", first, 500, "GRANT_FAILED");

        doReturn(GatewayInquiry.found("CANCELED", "pay-first", first, 500, 0, null, null))
                .when(gateway).inquireByPaymentKey("pay-first");
        agePayment(first, cutoff.minusMinutes(2));
        assertThat(recovery.recoverApproving()).isEqualTo(1);
        assertThat(paymentRows.findByOrderId(first).orElseThrow().getStatus().name()).isEqualTo("FAILED");
        assertThat(purchaseCount(existing)).isEqualTo(1);
        verify(gateway, times(1)).cancel("pay-first", first, 500, "GRANT_FAILED");
    }

    @Test
    void confirmAndWebhookCannotGrantWhileRecoveryHasClaimedCompensation() throws Exception {
        approveCreator(seller, true);
        String collection = onSaleCollection(seller);
        String order = prepare(collection);
        String key = "pay-race";
        CountDownLatch confirming = new CountDownLatch(1);
        CountDownLatch releaseApproval = new CountDownLatch(1);
        CountDownLatch canceling = new CountDownLatch(1);
        CountDownLatch releaseCancel = new CountDownLatch(1);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            confirming.countDown();
            assertThat(releaseApproval.await(15, TimeUnit.SECONDS)).isTrue();
            return GatewayApproval.succeeded(key, order, 500, OffsetDateTime.now(), "CARD");
        }).when(gateway).approve(order, key, 500);
        inquiryDone(order, key);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            canceling.countDown();
            assertThat(releaseCancel.await(15, TimeUnit.SECONDS)).isTrue();
            return GatewayCancellation.succeeded();
        }).when(gateway).cancel(key, order, 500, "GRANT_FAILED");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> confirmingOrder = pool.submit(() -> assertThatThrownBy(() -> payments.confirm(buyer, order, key, 500))
                    .isInstanceOfSatisfying(BusinessException.class, exception ->
                            assertThat(exception.getErrorCode()).isEqualTo(PaymentErrorCode.PAYMENT_IN_PROGRESS)));
            assertThat(confirming.await(10, TimeUnit.SECONDS)).isTrue();
            jdbc.update("UPDATE collections SET sale_enabled=false WHERE public_id=?::uuid", collection);
            agePayment(order, OffsetDateTime.now().minusMinutes(5));
            Future<Integer> recoveringOrder = pool.submit(recovery::recoverApproving);
            assertThat(canceling.await(10, TimeUnit.SECONDS)).isTrue();

            jdbc.update("UPDATE collections SET sale_enabled=true WHERE public_id=?::uuid", collection);
            releaseApproval.countDown();
            confirmingOrder.get(10, TimeUnit.SECONDS);
            postWebhook(webhookEvent(order, key)).andExpect(status().isOk());
            assertThat(purchaseCount(order)).isZero();
            assertThat(paymentRows.findByOrderId(order).orElseThrow().getFailedCode()).isEqualTo("GRANT_FAILED");

            releaseCancel.countDown();
            recoveringOrder.get(10, TimeUnit.SECONDS);
            assertThat(paymentRows.findByOrderId(order).orElseThrow().getStatus().name()).isEqualTo("FAILED");
            verify(gateway, times(1)).cancel(key, order, 500, "GRANT_FAILED");
        } finally {
            releaseApproval.countDown();
            releaseCancel.countDown();
            pool.shutdownNow();
            pool.awaitTermination(15, TimeUnit.SECONDS);
        }
    }

    @Test
    void keepsApprovingWhenWebhookInquiryFailsAndFailsWhenTossAborted() throws Exception {
        doReturn(GatewayApproval.unknown()).when(gateway).approve(anyString(), anyString(), anyInt());
        approveCreator(seller, true);
        String orderId = prepare(onSaleCollection(seller));
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-first\",\"amount\":500}"))
                .andExpect(status().isConflict());
        byte[] body = ("{\"eventType\":\"PAYMENT_STATUS_CHANGED\",\"data\":{\"orderId\":\"" + orderId
                + "\",\"paymentKey\":\"pay-first\"}}").getBytes(StandardCharsets.UTF_8);
        doReturn(GatewayInquiry.unknown("TOSS_UNREACHABLE")).when(gateway).inquireByPaymentKey("pay-first");
        postWebhook(body).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
                .isEqualTo("APPROVING");

        doReturn(GatewayInquiry.found("ABORTED", "pay-first", orderId, 500, 0, null, null))
                .when(gateway).inquireByPaymentKey("pay-first");
        assertThat(recovery.recoverApproving()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
                .isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE user_id = ?", Integer.class, buyer))
                .isZero();
    }

    @Test
    void revokesThePurchaseOnlyAfterAFullCancelIsConfirmed() throws Exception {
        approveCreator(seller, true);
        String orderId = approve(onSaleCollection(seller));
        String paymentKey = "pay-" + orderId;
        doReturn(GatewayInquiry.found("CANCELED", paymentKey, orderId, 500, 200, null, "카드"))
                .when(gateway).inquireByPaymentKey(paymentKey);
        byte[] body = ("{\"eventType\":\"PAYMENT_STATUS_CHANGED\",\"data\":{\"orderId\":\"" + orderId
                + "\",\"paymentKey\":\"" + paymentKey + "\",\"status\":\"CANCELED\"}}").getBytes(StandardCharsets.UTF_8);
        postWebhook(body).andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                "SELECT status FROM collection_purchases WHERE user_id = ?", String.class, buyer)).isEqualTo("ACTIVE");

        doReturn(GatewayInquiry.found("CANCELED", paymentKey, orderId, 500, 0, null, "카드"))
                .when(gateway).inquireByPaymentKey(paymentKey);
        postWebhook(body).andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                "SELECT status FROM collection_purchases WHERE user_id = ?", String.class, buyer)).isEqualTo("REFUNDED");
        postWebhook(body).andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM collection_purchases WHERE user_id = ? AND status = 'REFUNDED'", Integer.class, buyer))
                .isEqualTo(1);
    }

    @Test
    void listsEveryPaymentWhenOneCollectionIsDeleted() throws Exception {
        approveCreator(seller, true);
        String deleted = onSaleCollection(seller);
        String kept = onSaleCollection(seller);
        String deletedOrder = approve(deleted);
        String keptOrder = approve(kept);
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE public_id = ?::uuid", deleted);

        mvc.perform(get("/api/v1/me/payments").servletPath("/api/v1").with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.orderId=='" + deletedOrder + "')].targetId", hasItem(deleted)))
                .andExpect(jsonPath("$[?(@.orderId=='" + deletedOrder + "')].status", hasItem("APPROVED")))
                .andExpect(jsonPath("$[?(@.orderId=='" + deletedOrder + "')].amount", hasItem(500)))
                .andExpect(jsonPath("$[?(@.orderId=='" + keptOrder + "')].targetId", hasItem(kept)))
                .andExpect(jsonPath("$[?(@.orderId=='" + keptOrder + "')].purchaseId", hasItem(notNullValue())));
        mvc.perform(get("/api/v1/me/payments").servletPath("/api/v1").with(authentication(member(seller))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    private String prepare(String collectionId) throws Exception {
        String body = mvc.perform(post("/api/v1/payments/prepare").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"COLLECTION\",\"targetId\":\"" + collectionId + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.orderId");
    }

    private String startPending(String collectionId, String key) throws Exception {
        String order = prepare(collectionId);
        doReturn(GatewayApproval.unknown()).when(gateway).approve(order, key, 500);
        assertThatThrownBy(() -> payments.confirm(buyer, order, key, 500))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(PaymentErrorCode.PAYMENT_RESULT_UNKNOWN));
        return order;
    }

    private void inquiryDone(String order, String key) {
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return GatewayInquiry.found("DONE", key, order, 500, 500, OffsetDateTime.now(), "CARD");
        }).when(gateway).inquireByPaymentKey(key);
    }

    private void agePayment(String order, OffsetDateTime time) {
        jdbc.update("UPDATE payments SET updated_at=? WHERE order_id=?", time, order);
    }

    private int purchaseCount(String order) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM collection_purchases cp JOIN payments p ON p.id=cp.payment_id
                WHERE p.order_id=? AND cp.status='ACTIVE'
                """, Integer.class, order);
    }

    private static byte[] webhookEvent(String order, String key) {
        return ("{\"eventType\":\"PAYMENT_STATUS_CHANGED\",\"data\":{\"orderId\":\"" + order
                + "\",\"paymentKey\":\"" + key + "\"}}").getBytes(StandardCharsets.UTF_8);
    }

    private void postWhenReleased(CountDownLatch start, byte[] body) {
        try {
            start.await();
            postWebhook(body).andExpect(status().isOk());
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ResultActions postWebhook(byte[] body) throws Exception {
        String time = OffsetDateTime.now().toString();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("whsec_unit_fixture".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update(body);
        mac.update((byte) ':');
        mac.update(time.getBytes(StandardCharsets.UTF_8));
        String signature = "v1:" + Base64.getEncoder().encodeToString(mac.doFinal());
        return mvc.perform(post("/api/v1/payments/toss/webhook").servletPath("/api/v1")
                .contentType(MediaType.APPLICATION_JSON)
                .header("tosspayments-webhook-transmission-time", time)
                .header("tosspayments-webhook-signature", signature)
                .content(body));
    }

    private String approve(String collectionId) throws Exception {
        String orderId = prepare(collectionId);
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-" + orderId + "\",\"amount\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseId").isNumber());
        return orderId;
    }

    private String onSaleCollection(long ownerId) throws Exception {
        String id = collectionId(create(ownerId, "{\"title\":\"paid\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        for (int i = 0; i < 3; i++) {
            addPlace(ownerId, id);
        }
        mvc.perform(put("/api/v1/collections/" + id).servletPath("/api/v1").with(csrf())
                        .with(authentication(member(ownerId))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"saleStatus\":\"ON_SALE\"}"))
                .andExpect(status().isOk());
        return id;
    }

    private void approveCreator(long userId, boolean withFee) {
        long application = jdbc.queryForObject("""
                INSERT INTO creator_applications (user_id, category, intro, plan)
                VALUES (?, 'CAFE', 'Intro', 'Plan') RETURNING id
                """, Long.class, userId);
        long admin = jdbc.queryForObject("""
                INSERT INTO admins (username, password_hash, role, status)
                VALUES (?, 'fixture', 'OPERATOR', 'ACTIVE') RETURNING id
                """, Long.class, username());
        admins.add(admin);
        jdbc.update("""
                UPDATE creator_applications SET status = 'APPROVED', reviewer_admin_id = ?, reviewed_at = now()
                 WHERE id = ?
                """, admin, application);
        Long grade = null;
        if (withFee) {
            grade = jdbc.queryForObject("INSERT INTO creator_grades (name, fee_rate) VALUES (?, 0.10) RETURNING id",
                    Long.class, username());
            grades.add(grade);
        }
        jdbc.update("""
                INSERT INTO creators (user_id, approved_application_id, grade_id, status, approved_at)
                VALUES (?, ?, ?, 'APPROVED', now())
                """, userId, application, grade);
    }

    private ResultActions create(long userId, String body) throws Exception {
        return mvc.perform(post("/api/v1/collections").servletPath("/api/v1").with(csrf())
                .with(authentication(member(userId))).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String collectionId(ResultActions result) throws Exception {
        return JsonPath.read(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void addPlace(long ownerId, String collection) {
        long place = jdbc.queryForObject("""
                INSERT INTO places (source_type, owner_id, name, location, category, visibility)
                VALUES ('SYSTEM', NULL, 'test', ST_SetSRID(ST_MakePoint(127, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class);
        long saved = jdbc.queryForObject("""
                INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id
                """, Long.class, ownerId, place);
        jdbc.update("""
                INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
                SELECT id, ?, ?, place_count FROM collections WHERE public_id = ?::uuid
                """, saved, place, collection);
        jdbc.update("UPDATE collections SET place_count = place_count + 1 WHERE public_id = ?::uuid", collection);
    }

    private long user() {
        String name = username();
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class, name,
                name + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private static String username() {
        return "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
