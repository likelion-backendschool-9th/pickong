package com.pickong.collection.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.common.security.LoginUser;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 탈퇴 익명화(UserWithdrawalUseCase.anonymize) → UserWithdrawnEvent → CollectionWithdrawalListener 흐름을 실제로 확인합니다 (#357).
 * 판매한 컬렉션도 소프트 삭제되고, 구매 기록과 구매자의 스냅샷 열람은 그대로인지 봅니다.
 * <p>
 * anonymize가 자기 트랜잭션에서 커밋하므로 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CollectionWithdrawalIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    CollectionCommandUseCase collections;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long seller;
    private long buyer;
    private long free;
    private long sold;
    private long alreadyDeleted;
    private long othersCollection;
    private long purchaseId;
    private OffsetDateTime deletedEarlier;

    @BeforeEach
    void setUp() {
        seller = user();
        buyer = user();
        // 탈퇴 신청 후 30일이 지나 익명화할 때가 된 회원
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", seller);

        free = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility) VALUES (?, '무료 컬렉션', 'PUBLIC') RETURNING id
                """, Long.class, seller);
        // 실제로는 탈퇴 신청 때 트리거가 판매를 이미 멈춥니다(V202612040933). 여기서는 판매 중으로 넣어
        // 트리거를 거치지 않은 데이터도 이 정리가 판매를 멈추는지 봅니다.
        sold = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, price, sale_enabled)
                VALUES (?, '판매 중 컬렉션', 'PUBLIC', 1900, TRUE) RETURNING id
                """, Long.class, seller);
        alreadyDeleted = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, deleted_at)
                VALUES (?, '지운 컬렉션', 'PUBLIC', now() - interval '3 days') RETURNING id
                """, Long.class, seller);
        deletedEarlier = deletedAt(alreadyDeleted);
        othersCollection = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, price, sale_enabled)
                VALUES (?, '다른 회원 컬렉션', 'PUBLIC', 1900, TRUE) RETURNING id
                """, Long.class, buyer);

        long versionId = jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, 1, '구매 당시 제목', 0, 'GREEN', 1, decode(repeat('ab', 32), 'hex')) RETURNING id
                """, Long.class, sold);
        long paymentId = jdbc.queryForObject("""
                INSERT INTO payments (order_id, user_id, purpose, target_id, amount, status, created_at, updated_at)
                VALUES (?, ?, 'COLLECTION', ?, 1900, 'APPROVED', now(), now()) RETURNING id
                """, Long.class, "order-" + UUID.randomUUID(), buyer, sold);
        purchaseId = jdbc.queryForObject("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 1900, 0.33, 627, 'ACTIVE', now(), now()) RETURNING id
                """, Long.class, sold, buyer, seller, paymentId, versionId);
    }

    /** 버전 행은 불변 트리거가 지우지 못하게 막으므로, 커밋한 준비 데이터를 지우는 이 정리에서만 잠시 끕니다 (CollectionIntegrationTest와 같음). */
    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM collection_purchases WHERE user_id = ?", buyer);
        jdbc.update("DELETE FROM payments WHERE user_id = ?", buyer);
        jdbc.execute("ALTER TABLE collection_versions DISABLE TRIGGER collection_immutable_versions");
        try {
            jdbc.update("DELETE FROM collection_versions WHERE collection_id = ?", sold);
        } finally {
            jdbc.execute("ALTER TABLE collection_versions ENABLE TRIGGER collection_immutable_versions");
        }
        for (long id : new long[] {seller, buyer}) {
            jdbc.update("DELETE FROM collections WHERE owner_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("익명화하면 그 회원의 컬렉션이 판매한 것까지 소프트 삭제 · 판매 중지되고, 다른 회원 것은 그대로다")
    void softDeletesWithdrawnUsersCollections() {
        assertThat(withdrawals.anonymize(seller)).isTrue();

        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, seller)).isEqualTo("WITHDRAWN");
        for (long id : new long[] {free, sold}) {
            assertThat(deletedAt(id)).isNotNull();
            assertThat(saleEnabled(id)).isFalse();
        }
        // 이미 지운 컬렉션은 건너뜀: 삭제 시각이 그대로
        assertThat(deletedAt(alreadyDeleted)).isEqualTo(deletedEarlier);
        assertThat(deletedAt(othersCollection)).isNull();
        assertThat(saleEnabled(othersCollection)).isTrue();
    }

    @Test
    @DisplayName("판매한 컬렉션의 구매 기록은 남고, 구매자는 산 버전(스냅샷)을 계속 본다")
    void buyerKeepsSnapshot() throws Exception {
        assertThat(withdrawals.anonymize(seller)).isTrue();

        assertThat(jdbc.queryForObject("SELECT status FROM collection_purchases WHERE id = ?", String.class, purchaseId))
                .isEqualTo("ACTIVE");
        mvc.perform(get("/api/v1/me/purchases/" + purchaseId + "/snapshot").servletPath("/api/v1")
                        .with(authentication(member(buyer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("구매 당시 제목"));
    }

    @Test
    @DisplayName("다시 불러도 결과가 같다 (이미 지운 컬렉션은 건너뜀)")
    void idempotent() {
        assertThat(withdrawals.anonymize(seller)).isTrue();
        OffsetDateTime first = deletedAt(free);

        collections.deleteAllOf(seller);

        assertThat(deletedAt(free)).isEqualTo(first);
        assertThat(deletedAt(othersCollection)).isNull();
    }

    private OffsetDateTime deletedAt(long collectionId) {
        return jdbc.queryForObject("SELECT deleted_at FROM collections WHERE id = ?", OffsetDateTime.class, collectionId);
    }

    private boolean saleEnabled(long collectionId) {
        return jdbc.queryForObject("SELECT sale_enabled FROM collections WHERE id = ?", Boolean.class, collectionId);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private long user() {
        String name = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, name, name + "@example.com");
    }
}
