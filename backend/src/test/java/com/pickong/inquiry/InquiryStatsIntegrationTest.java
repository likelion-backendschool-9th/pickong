package com.pickong.inquiry;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.inquiry.application.dto.InquiryStats;
import com.pickong.inquiry.application.dto.InquiryView;
import com.pickong.inquiry.application.port.in.AdminInquiryStatsUseCase;
import com.pickong.inquiry.application.port.in.AdminInquiryUseCase;
import com.pickong.inquiry.application.port.in.InquiryUseCase;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class InquiryStatsIntegrationTest {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    @Autowired AdminInquiryStatsUseCase stats;
    @Autowired InquiryUseCase inquiries;
    @Autowired AdminInquiryUseCase adminInquiries;
    @Autowired JdbcTemplate jdbc;

    @Test
    void countsByTypeStatusDayAndAdminFromRealRows() {
        long member = user();
        long admin = admin("stats-admin-a");
        InquiryView resolved = inquiries.create(member, InquiryType.PAYMENT, "결제 문의");
        InquiryView pending = inquiries.create(member, InquiryType.PAYMENT, "접수 중");
        InquiryView cancelled = inquiries.create(member, InquiryType.ACCOUNT, "취소할 문의");
        inquiries.cancel(member, cancelled.id());
        // 결제 문의를 2시간 걸려 처리한 것으로 만들고, 접수 중 문의는 5일 전에 접수한 것으로 만듦
        jdbc.update("UPDATE user_inquiries SET created_at = now() - interval '2 hours' WHERE public_id = ?", resolved.id());
        adminInquiries.resolve(admin, resolved.id());
        jdbc.update("UPDATE user_inquiries SET created_at = now() - interval '5 days' WHERE public_id = ?", pending.id());

        InquiryStats result = stats.stats(7);

        assertThat(result.total()).isEqualTo(3);
        assertThat(result.status()).isEqualTo(new InquiryStats.StatusCount(1, 1, 1));
        assertThat(result.byType()).extracting(InquiryStats.TypeStat::count).containsExactly(1L, 0L, 0L, 2L, 0L);
        assertThat(result.avgResolveMinutes()).isBetween(119.0, 121.5);
        assertThat(result.byAdmin()).containsExactly(new InquiryStats.AdminCount("stats-admin-a", 1));
        assertThat(result.staleCount()).isEqualTo(1);
        assertThat(result.oldestPendingAt()).isNotNull();
        // 한 회원이 세 번 문의했으므로 문의한 회원 1명, 그중 재문의 1명
        assertThat(result.members()).isEqualTo(new InquiryStats.MemberCount(1, 1));
        var payment = result.byType().stream().filter(t -> t.type() == InquiryType.PAYMENT).findFirst().orElseThrow();
        assertThat(payment.resolved()).isEqualTo(1);
        assertThat(payment.pending()).isEqualTo(1);
        assertThat(payment.avgResolveMinutes()).isBetween(119.0, 121.5);
        assertThat(result.daily()).hasSize(7);
        long dailySum = result.daily().stream().flatMap(d -> d.byType().values().stream()).mapToLong(Long::longValue).sum();
        assertThat(dailySum).isEqualTo(result.total());
    }

    @Test
    void usesKoreanMidnightAndPreviousPeriodForComparison() {
        long member = user();
        LocalDate today = OffsetDateTime.now().atZoneSameInstant(KOREA).toLocalDate();
        // 한국 시간 어제 23시 30분은 어제 날짜로 셈
        InquiryView lateYesterday = inquiries.create(member, InquiryType.OTHER, "어제 밤");
        jdbc.update("UPDATE user_inquiries SET created_at = ?::timestamptz WHERE public_id = ?",
                today.minusDays(1).atTime(23, 30).atZone(KOREA).toOffsetDateTime(), lateYesterday.id());
        // 앞 기간(8일 전부터 14일 전)에 접수된 문의는 previousTotal에만 셈
        InquiryView old = inquiries.create(member, InquiryType.PLACE, "지난 기간");
        jdbc.update("UPDATE user_inquiries SET created_at = ?::timestamptz WHERE public_id = ?",
                today.minusDays(10).atTime(12, 0).atZone(KOREA).toOffsetDateTime(), old.id());
        // 기간보다 훨씬 오래된 문의는 어디에도 세지 않음
        InquiryView ancient = inquiries.create(member, InquiryType.CONTENT, "아주 오래전");
        jdbc.update("UPDATE user_inquiries SET created_at = ?::timestamptz WHERE public_id = ?",
                today.minusDays(40).atTime(12, 0).atZone(KOREA).toOffsetDateTime(), ancient.id());

        InquiryStats result = stats.stats(7);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.previousTotal()).isEqualTo(1);
        var yesterday = result.daily().stream().filter(d -> d.date().equals(today.minusDays(1))).findFirst().orElseThrow();
        assertThat(yesterday.byType()).containsEntry(InquiryType.OTHER, 1L);
        assertThat(result.daily().getLast().date()).isEqualTo(today);
    }

    @Test
    void placesKoreanSundayNightAndMondayMidnightInDifferentHeatmapRows() {
        long member = user();
        LocalDate today = OffsetDateTime.now().atZoneSameInstant(KOREA).toLocalDate();
        LocalDate monday = today.minusDays(today.getDayOfWeek().getValue() - 1L);
        LocalDate sundayDate = today.minusDays(today.getDayOfWeek().getValue() % 7);
        InquiryView sunday = inquiries.create(member, InquiryType.OTHER, "일요일 밤");
        InquiryView earlyMonday = inquiries.create(member, InquiryType.OTHER, "월요일 자정");
        jdbc.update("UPDATE user_inquiries SET created_at = ?::timestamptz WHERE public_id = ?",
                sundayDate.atTime(23, 30).atZone(KOREA).toOffsetDateTime(), sunday.id());
        jdbc.update("UPDATE user_inquiries SET created_at = ?::timestamptz WHERE public_id = ?",
                monday.atTime(0, 30).atZone(KOREA).toOffsetDateTime(), earlyMonday.id());

        InquiryStats result = stats.stats(7);
        assertThat(result.heatmap().get(6).get(23)).isEqualTo(1);
        assertThat(result.heatmap().get(0).get(0)).isEqualTo(1);
        assertThat(result.heatmap().stream().flatMap(java.util.List::stream).mapToLong(Long::longValue).sum())
                .isEqualTo(result.total());
    }

    @Test
    void emptyPeriodReturnsZerosAndNulls() {
        InquiryStats result = stats.stats(30);

        assertThat(result.total()).isZero();
        assertThat(result.members()).isEqualTo(new InquiryStats.MemberCount(0, 0));
        assertThat(result.byType()).hasSize(5).allSatisfy(t -> assertThat(t.count()).isZero());
        assertThat(result.avgResolveMinutes()).isNull();
        assertThat(result.byAdmin()).isEmpty();
        assertThat(result.daily()).hasSize(30);
    }

    private long user() {
        String name = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users(username, status) VALUES (?, 'ACTIVE') RETURNING id", Long.class, name);
    }

    private long admin(String name) {
        return jdbc.queryForObject("""
                INSERT INTO admins(username, password_hash, role, status)
                VALUES (?, 'test-only', 'STAFF', 'ACTIVE') RETURNING id
                """, Long.class, name);
    }
}
