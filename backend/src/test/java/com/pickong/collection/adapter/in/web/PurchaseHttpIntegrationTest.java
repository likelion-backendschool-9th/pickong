package com.pickong.collection.adapter.in.web;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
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
    private long seller;
    private long purchaseId;
    private UUID collectionPublicId;

    @BeforeEach
    void setUp() {
        buyer = user("buyer");
        other = user("other");
        seller = user("seller");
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
                .andExpect(jsonPath("$[0].feeAmount").value(627))
                .andExpect(jsonPath("$[0].title").value("구매 당시 제목"))
                .andExpect(jsonPath("$[0].sellerId").value(seller));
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
    void collectionDetailPointsOnlyTheBuyerAtTheActivePurchase() throws Exception {
        mvc.perform(get("/api/v1/collections/" + collectionPublicId).servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPurchased").value(true))
                .andExpect(jsonPath("$.purchaseId").value(purchaseId))
                .andExpect(jsonPath("$.canPurchase").value(false))
                .andExpect(jsonPath("$.isLocked").value(true))
                .andExpect(jsonPath("$.title").value("구매한 컬렉션"));
        mvc.perform(get("/api/v1/collections/" + collectionPublicId).servletPath("/api/v1")
                        .with(authentication(member(other))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPurchased").value(false))
                .andExpect(jsonPath("$.purchaseId").value(nullValue()));
        mvc.perform(get("/api/v1/collections/" + collectionPublicId).servletPath("/api/v1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPurchased").value(false))
                .andExpect(jsonPath("$.purchaseId").value(nullValue()));

        jdbc.update("UPDATE collections SET title = '수정된 현재 제목', sale_enabled = FALSE WHERE public_id = ?",
                collectionPublicId);
        mvc.perform(get("/api/v1/collections/" + collectionPublicId).servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("수정된 현재 제목"))
                .andExpect(jsonPath("$.isPurchased").value(true));
        mvc.perform(get("/api/v1/me/purchases/" + purchaseId + "/snapshot").servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("구매 당시 제목"));

        jdbc.update("UPDATE collection_purchases SET status = 'REFUNDED', updated_at = now() WHERE id = ?", purchaseId);
        mvc.perform(get("/api/v1/collections/" + collectionPublicId).servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPurchased").value(false))
                .andExpect(jsonPath("$.purchaseId").value(nullValue()))
                .andExpect(jsonPath("$.isLocked").value(true));
    }

    @Test
    void listsDeletedHiddenAndRefundedPurchasesTogether() throws Exception {
        long deleted = purchase("삭제된 당시 제목", true, false, "ACTIVE", 2100);
        long hidden = purchase("비공개 당시 제목", false, true, "ACTIVE", 2200);
        long refunded = purchase("환불된 당시 제목", false, false, "REFUNDED", 2300);

        mvc.perform(get("/api/v1/me/purchases").servletPath("/api/v1").with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[?(@.title == '삭제된 당시 제목')].collectionId", hasItem(notNullValue())))
                .andExpect(jsonPath("$[?(@.title == '비공개 당시 제목')].status", hasItem("ACTIVE")))
                .andExpect(jsonPath("$[?(@.title == '환불된 당시 제목')].status", hasItem("REFUNDED")));
        mvc.perform(get("/api/v1/me/purchases/" + deleted).servletPath("/api/v1").with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("삭제된 당시 제목"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/api/v1/me/purchases/" + deleted + "/snapshot").servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("삭제된 당시 제목"));
        mvc.perform(get("/api/v1/me/purchases/" + refunded).servletPath("/api/v1").with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"));
        mvc.perform(get("/api/v1/me/purchases/" + refunded + "/snapshot").servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PURCHASE_SNAPSHOT_CLOSED"));
        mvc.perform(get("/api/v1/me/purchases/" + hidden + "/snapshot").servletPath("/api/v1")
                        .with(authentication(member(other))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PURCHASE_NOT_FOUND"));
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

    private long purchase(String versionTitle, boolean deleted, boolean hidden, String status, int amount) {
        long collectionId = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, price, sale_enabled, hidden_at, deleted_at)
                VALUES (?, '현재 제목', 'PUBLIC', ?, TRUE,
                    CASE WHEN ? THEN now() ELSE NULL END,
                    CASE WHEN ? THEN now() ELSE NULL END) RETURNING id
                """, Long.class, seller, amount, hidden, deleted);
        if (hidden) {
            jdbc.update("""
                    UPDATE collections
                    SET visibility = 'PRIVATE', price = NULL, sale_enabled = FALSE
                    WHERE id = ?
                    """, collectionId);
        }
        long versionId = jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, 1, ?, 0, 'GREEN', 1, decode(repeat('cd', 32), 'hex')) RETURNING id
                """, Long.class, collectionId, versionTitle);
        long paymentId = jdbc.queryForObject("""
                INSERT INTO payments (
                    order_id, user_id, purpose, target_id, amount, status, created_at, updated_at
                ) VALUES (?, ?, 'COLLECTION', ?, ?, 'APPROVED', now(), now()) RETURNING id
                """, Long.class, "order-" + UUID.randomUUID(), buyer, collectionId, amount);
        return jdbc.queryForObject("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, 0.10, ?, ?, now(), now()) RETURNING id
                """, Long.class, collectionId, buyer, seller, paymentId, versionId, amount, amount / 10, status);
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
