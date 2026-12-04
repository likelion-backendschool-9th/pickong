package com.pickong.collection.adapter.in.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PurchaseHttpIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long buyer;
    private long other;
    private long purchaseId;
    private UUID collectionPublicId;

    @BeforeEach
    void setUp() {
        buyer = user("buyer");
        other = user("other");
        long seller = user("seller");
        long collectionId = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, price, sale_enabled)
                VALUES (?, '구매한 컬렉션', 'PUBLIC', 1900, TRUE) RETURNING id
                """, Long.class, seller);
        collectionPublicId = jdbc.queryForObject("SELECT public_id FROM collections WHERE id = ?", UUID.class, collectionId);
        long versionId = jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, 1, '구매 당시 제목', 0, 'GREEN', 1, decode(repeat('ab', 32), 'hex')) RETURNING id
                """, Long.class, collectionId);
        long paymentId = jdbc.queryForObject("""
                INSERT INTO payments (
                    order_id, user_id, purpose, target_id, amount, status, created_at, updated_at
                ) VALUES (?, ?, 'COLLECTION', ?, 1900, 'APPROVED', now(), now()) RETURNING id
                """, Long.class, "order-" + buyer, buyer, collectionId);
        purchaseId = jdbc.queryForObject("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 1900, 0.33, 627, 'ACTIVE', now(), now()) RETURNING id
                """, Long.class, collectionId, buyer, seller, paymentId, versionId);
    }

    @Test
    void listsAndReadsOnlyTheBuyersPurchase() throws Exception {
        mvc.perform(get("/api/v1/me/purchases").servletPath("/api/v1").with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(purchaseId))
                .andExpect(jsonPath("$[0].collectionId").value(collectionPublicId.toString()))
                .andExpect(jsonPath("$[0].amount").value(1900))
                .andExpect(jsonPath("$[0].feeAmount").value(627));
        mvc.perform(get("/api/v1/me/purchases/" + purchaseId).servletPath("/api/v1").with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/api/v1/me/purchases/" + purchaseId).servletPath("/api/v1").with(authentication(member(other))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PURCHASE_NOT_FOUND"));
        mvc.perform(get("/api/v1/me/purchases").servletPath("/api/v1").with(authentication(member(other))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void readsASnapshotWithoutWritingAndRecordsTheFirstOpenOnce() throws Exception {
        mvc.perform(get("/api/v1/me/purchases/" + purchaseId + "/snapshot").servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("구매 당시 제목"))
                .andExpect(jsonPath("$.firstViewedAt").doesNotExist());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT first_viewed_at FROM collection_purchases WHERE id = ?", Object.class, purchaseId)).isNull();

        mvc.perform(post("/api/v1/me/purchases/" + purchaseId + "/snapshot/open").servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstViewedAt").isNotEmpty());
        var first = jdbc.queryForObject(
                "SELECT first_viewed_at FROM collection_purchases WHERE id = ?", Object.class, purchaseId);

        mvc.perform(post("/api/v1/me/purchases/" + purchaseId + "/snapshot/open").servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(buyer))))
                .andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT first_viewed_at FROM collection_purchases WHERE id = ?", Object.class, purchaseId)).isEqualTo(first);
    }

    @Test
    void hidesARefundedSnapshot() throws Exception {
        jdbc.update("UPDATE collection_purchases SET status = 'REFUNDED', updated_at = now() WHERE id = ?", purchaseId);
        mvc.perform(get("/api/v1/me/purchases/" + purchaseId + "/snapshot").servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PURCHASE_SNAPSHOT_CLOSED"));
        mvc.perform(post("/api/v1/me/purchases/" + purchaseId + "/snapshot/open").servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(buyer))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PURCHASE_SNAPSHOT_CLOSED"));
    }

    private long user(String role) {
        String username = role + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        long id = jdbc.queryForObject(
                "INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class, username,
                username + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
