package com.pickong.plan.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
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

/**
 * 탈퇴 익명화(UserWithdrawalUseCase.anonymize) → UserWithdrawnEvent → PlanWithdrawalListener 흐름을 실제로 확인합니다 (#342).
 * <p>
 * anonymize가 자기 트랜잭션에서 커밋하므로 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 * PlanIntegrationTest와 같은 설정(@AutoConfigureMockMvc 포함)이라 Spring 컨텍스트를 새로 만들지 않고 함께 씁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PlanWithdrawalIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;
    private long place;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
        // 탈퇴 신청 후 30일이 지나 익명화할 때가 된 회원
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", me);
        place = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', '카페', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class);
        for (long id : new long[] {me, other}) {
            long plan = jdbc.queryForObject(
                    "INSERT INTO plans (user_id, title, plan_date, memo) VALUES (?, '일정', DATE '2026-12-12', '친구와') RETURNING id",
                    Long.class, id);
            jdbc.update("INSERT INTO plan_items (plan_id, place_id, sort_order) VALUES (?, ?, 0)", plan, place);
            jdbc.update("INSERT INTO plan_route_walking_uses (user_id, used_at) VALUES (?, now())", id);
        }
    }

    @AfterEach
    void tearDown() {
        for (long id : new long[] {me, other}) {
            jdbc.update("DELETE FROM plans WHERE user_id = ?", id);
            jdbc.update("DELETE FROM plan_route_walking_uses WHERE user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
        jdbc.update("DELETE FROM places WHERE id = ?", place);
    }

    @Test
    @DisplayName("익명화하면 그 회원의 일정과 장소 · 동선 추천 호출 이력(#416)이 지워지고, 다른 회원 것은 그대로다")
    void deletesOnlyWithdrawnUsersPlans() {
        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, me)).isEqualTo("WITHDRAWN");
        assertThat(plans(me)).isZero();
        assertThat(items(me)).isZero();
        assertThat(plans(other)).isOne();
        assertThat(items(other)).isOne();
        assertThat(walkingUses(me)).isZero();
        assertThat(walkingUses(other)).isOne();
    }

    private int walkingUses(long userId) {
        return jdbc.queryForObject("SELECT count(*) FROM plan_route_walking_uses WHERE user_id = ?", Integer.class, userId);
    }

    @Test
    @DisplayName("일정이 없는 회원도 익명화된다 (지울 것이 없으면 아무것도 하지 않음)")
    void nothingToDelete() {
        jdbc.update("DELETE FROM plans WHERE user_id = ?", me);

        assertThat(withdrawals.anonymize(me)).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, me)).isEqualTo("WITHDRAWN");
    }

    private int plans(long userId) {
        return jdbc.queryForObject("SELECT count(*) FROM plans WHERE user_id = ?", Integer.class, userId);
    }

    private int items(long userId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM plan_items i JOIN plans p ON p.id = i.plan_id WHERE p.user_id = ?", Integer.class, userId);
    }

    private long user() {
        String name = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, name, name + "@example.com");
    }
}
