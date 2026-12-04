package com.pickong.payment.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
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
import com.pickong.common.security.LoginUser;
import com.pickong.payment.application.port.out.GatewayApproval;
import com.pickong.payment.application.port.out.GatewayCancellation;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PaymentHttpIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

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
        when(gateway.approve(anyString(), anyString(), anyInt())).thenAnswer(invocation -> GatewayApproval.succeeded(
                invocation.getArgument(1), invocation.getArgument(0), invocation.getArgument(2),
                OffsetDateTime.parse("2026-12-04T12:00:00Z"), "CARD"));
        when(gateway.cancel(anyString(), anyString(), anyInt())).thenReturn(GatewayCancellation.succeeded());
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
                .andExpect(jsonPath("$.targetId").value(collectionId))
                .andReturn().getResponse().getContentAsString();
        String orderId = JsonPath.read(body, "$.orderId");

        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-key\",\"amount\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.paymentKey").value("pay-key"));
        mvc.perform(post("/api/v1/payments/confirm").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + orderId + "\",\"paymentKey\":\"pay-key\",\"amount\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        verify(gateway, times(1)).approve(anyString(), anyString(), anyInt());

        Long paymentId = jdbc.queryForObject("SELECT id FROM payments WHERE order_id = ?", Long.class, orderId);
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
                .andExpect(jsonPath("$.code").value("COLLECTION_SNAPSHOT_LOCATION_INVALID"));
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases WHERE user_id = ?", Integer.class, buyer))
                .isZero();
        verify(gateway, times(1)).cancel(anyString(), anyString(), anyInt());
    }

    private String prepare(String collectionId) throws Exception {
        String body = mvc.perform(post("/api/v1/payments/prepare").servletPath("/api/v1").with(csrf())
                        .with(authentication(member(buyer))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"COLLECTION\",\"targetId\":\"" + collectionId + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.orderId");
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
