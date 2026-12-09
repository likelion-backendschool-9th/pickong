package com.pickong.notification.adapter.out.persistence.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.dto.PlanReminderTarget;
import com.pickong.notification.application.port.in.NotificationUseCase;
import com.pickong.notification.application.port.out.PlanReminderQueryPort;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 일정 알림 대상 찾기 (#479): 실제 마이그레이션과 SQL로 알릴 시각 · 상태 · 장소 · 회원 상태 · 이미 알림을 확인합니다. 테스트마다 롤백합니다.
 * 지금은 한국 시간 2026-12-07 20:00, 따라잡는 범위는 17:00부터입니다. 일정은 모두 그 전(12월 1일)에 만든 것으로 넣습니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class PlanReminderQueryIntegrationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 20, 0);
    private static final LocalDateTime SINCE = NOW.minusHours(3);
    private static final String LONG_AGO = "2026-12-01T00:00:00+09:00";

    @Autowired
    PlanReminderQueryPort query;

    @Autowired
    NotificationUseCase notifications;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long place;

    @BeforeEach
    void setUp() {
        me = insertUser("ACTIVE");
        place = insertPlace(null);
    }

    @Test
    @DisplayName("기본(전날 20시): 내일 일정은 계획 중 · 계획 완료 모두 알리고, 다녀온 일정 · 모레 일정은 알리지 않음")
    void defaultDayBefore() {
        long planning = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, place);
        long upcoming = insertPlan(me, "2026-12-08", "UPCOMING", LONG_AGO, place);
        long done = insertPlan(me, "2026-12-08", "DONE", LONG_AGO, place);
        long later = insertPlan(me, "2026-12-09", "PLANNING", LONG_AGO, place);
        long today = insertPlan(me, "2026-12-07", "PLANNING", LONG_AGO, place);

        assertThat(due()).contains(target(planning), target(upcoming))
                .doesNotContain(target(done), target(later), target(today));
    }

    @Test
    @DisplayName("보이는 장소가 없는 일정(장소 없음 · 지운 장소 · 남의 비공개 장소)은 알리지 않음. 내가 만든 비공개 장소는 보임")
    void needsVisiblePlace() {
        long other = insertUser("ACTIVE");
        long deleted = insertPlace(null);
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", deleted);
        long othersPrivate = insertPlace(other);
        long myPrivate = insertPlace(me);

        long empty = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, null);
        long onlyDeleted = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, deleted);
        long onlyOthersPrivate = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, othersPrivate);
        long mine = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, myPrivate);

        assertThat(due()).contains(target(mine))
                .doesNotContain(target(empty), target(onlyDeleted), target(onlyOthersPrivate));
    }

    @Test
    @DisplayName("알릴 시각(전날 20시) 뒤에 만든 일정은 알리지 않음")
    void createdAfterRemindTime() {
        long before = insertPlan(me, "2026-12-08", "PLANNING", "2026-12-07T19:59:00+09:00", place);
        long after = insertPlan(me, "2026-12-08", "PLANNING", "2026-12-07T20:30:00+09:00", place);

        assertThat(due()).contains(target(before)).doesNotContain(target(after));
    }

    @Test
    @DisplayName("날짜를 옮긴 일정(#495): 알릴 시각 전에 옮겼으면 알리고, 뒤에 옮겼으면 만든 시각과 같이 알리지 않음")
    void dateChangedAfterRemindTime() {
        long movedBefore = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, place);
        long movedAfter = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, place);
        jdbc.update("UPDATE plans SET date_changed_at = CAST(? AS timestamptz) WHERE id = ?", "2026-12-07T19:59:00+09:00", movedBefore);
        jdbc.update("UPDATE plans SET date_changed_at = CAST(? AS timestamptz) WHERE id = ?", "2026-12-07T20:30:00+09:00", movedAfter);

        assertThat(due()).contains(target(movedBefore)).doesNotContain(target(movedAfter));
    }

    @Test
    @DisplayName("회원이 고른 시각: 당일 18시는 따라잡는 범위 안이라 알리고, 당일 8시는 이미 지나 알리지 않음")
    void chosenTime() {
        long sameDay18 = insertUser("ACTIVE");
        setTime(sameDay18, "SAME_DAY", 18);
        long sameDay8 = insertUser("ACTIVE");
        setTime(sameDay8, "SAME_DAY", 8);
        long dayBefore21 = insertUser("ACTIVE");
        setTime(dayBefore21, "DAY_BEFORE", 21);

        long due18 = insertPlan(sameDay18, "2026-12-07", "PLANNING", LONG_AGO, place);
        long missed8 = insertPlan(sameDay8, "2026-12-07", "PLANNING", LONG_AGO, place);
        long notYet21 = insertPlan(dayBefore21, "2026-12-08", "PLANNING", LONG_AGO, place);

        assertThat(due()).contains(target(sameDay18, due18))
                .doesNotContain(target(sameDay8, missed8), target(dayBefore21, notYet21));
    }

    @Test
    @DisplayName("경계값: 알릴 시각이 지금(20:00)과 같으면 알리고, 따라잡는 범위의 시작(17:00)과 같으면 이미 지난 실행 몫이라 알리지 않음")
    void boundaries() {
        long atNow = insertUser("ACTIVE");
        setTime(atNow, "DAY_BEFORE", 20);
        long atSince = insertUser("ACTIVE");
        setTime(atSince, "DAY_BEFORE", 17);

        long dueAtNow = insertPlan(atNow, "2026-12-08", "PLANNING", LONG_AGO, place);
        long dueAtSince = insertPlan(atSince, "2026-12-08", "PLANNING", LONG_AGO, place);

        assertThat(due()).contains(target(atNow, dueAtNow))
                .doesNotContain(target(atSince, dueAtSince));
    }

    @Test
    @DisplayName("정상 회원이 아니면(정지 · 탈퇴 중) 알리지 않음")
    void activeOnly() {
        long suspended = insertUser("SUSPENDED");
        long plan = insertPlan(suspended, "2026-12-08", "PLANNING", LONG_AGO, place);

        assertThat(due()).doesNotContain(target(suspended, plan));
    }

    @Test
    @DisplayName("이미 알린 일정은 다시 찾지 않고, 같은 일정을 두 번 저장해도 알림은 하나")
    void onlyOnce() {
        long plan = insertPlan(me, "2026-12-08", "PLANNING", LONG_AGO, place);

        assertThat(notifications.notify(NewNotification.planReminder(me, plan))).isTrue();
        assertThat(notifications.notify(NewNotification.planReminder(me, plan))).isFalse();

        assertThat(due()).doesNotContain(target(plan));
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE user_id = ? AND type = 'PLAN_REMINDER' AND target_id = ?",
                Integer.class, me, plan)).isEqualTo(1);
    }

    // ---- 데이터 ----

    private List<PlanReminderTarget> due() {
        return query.findDue(SINCE, NOW);
    }

    private PlanReminderTarget target(long planId) {
        return new PlanReminderTarget(me, planId);
    }

    private static PlanReminderTarget target(long userId, long planId) {
        return new PlanReminderTarget(userId, planId);
    }

    private long insertUser(String status) {
        String username = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email, status) VALUES (?, ?, ?) RETURNING id",
                Long.class, username, username + "@example.com", status);
    }

    private void setTime(long userId, String day, int hour) {
        jdbc.update("INSERT INTO user_settings (user_id, plan_reminder_day, plan_reminder_hour) VALUES (?, ?, ?)",
                userId, day, hour);
    }

    /** ownerId가 null이면 공개 장소, 있으면 그 회원의 비공개 장소 */
    private long insertPlace(Long ownerId) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id)
                VALUES (?, '장소', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', ?, ?)
                RETURNING id
                """, Long.class, ownerId == null ? "SYSTEM" : "CUSTOM", ownerId == null ? "PUBLIC" : "PRIVATE", ownerId);
    }

    /** placeId가 null이면 장소 없는 일정 */
    private long insertPlan(long userId, String date, String status, String createdAt, Long placeId) {
        long plan = jdbc.queryForObject("""
                INSERT INTO plans (user_id, title, plan_date, status, created_at)
                VALUES (?, '일정', CAST(? AS date), ?, CAST(? AS timestamptz)) RETURNING id
                """, Long.class, userId, date, status, createdAt);
        if (placeId != null) {
            jdbc.update("INSERT INTO plan_items (plan_id, place_id, sort_order) VALUES (?, ?, 0)", plan, placeId);
        }
        return plan;
    }
}
