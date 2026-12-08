package com.pickong.inquiry.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.inquiry.application.dto.InquiryStats;
import com.pickong.inquiry.application.port.out.AdminInquiryStatsPort;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AdminInquiryStatsServiceTest {

    /** 한국 시간 2026-12-08 12:00 */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), ZoneOffset.UTC);

    private OffsetDateTime capturedFrom;
    private OffsetDateTime capturedTo;
    private OffsetDateTime capturedStaleBefore;

    private AdminInquiryStatsService service(List<AdminInquiryStatsPort.Bucket> buckets, long previous,
            AdminInquiryStatsPort.Pending pending) {
        return service(buckets, Map.of(InquiryType.OTHER, previous), pending, new AdminInquiryStatsPort.Members(0, 0));
    }

    private AdminInquiryStatsService service(List<AdminInquiryStatsPort.Bucket> buckets,
            Map<InquiryType, Long> previous, AdminInquiryStatsPort.Pending pending,
            AdminInquiryStatsPort.Members members) {
        return new AdminInquiryStatsService(new AdminInquiryStatsPort() {
            @Override
            public List<Bucket> buckets(OffsetDateTime from, OffsetDateTime to) {
                capturedFrom = from;
                capturedTo = to;
                return buckets;
            }

            @Override
            public Map<InquiryType, Long> countsByType(OffsetDateTime from, OffsetDateTime to) {
                return previous;
            }

            @Override
            public Members members(OffsetDateTime from, OffsetDateTime to) {
                return members;
            }

            @Override
            public Pending pending(OffsetDateTime staleBefore) {
                capturedStaleBefore = staleBefore;
                return pending;
            }
        }, CLOCK);
    }

    private static AdminInquiryStatsPort.Bucket bucket(String date, InquiryType type, InquiryStatus status,
            String admin, long count, double seconds) {
        return new AdminInquiryStatsPort.Bucket(LocalDate.parse(date), LocalDate.parse(date).getDayOfWeek().getValue(),
                12, type, status, admin, count, seconds, count == 0 ? 0 : seconds / count);
    }

    @Test
    void rejectsDaysOtherThanSevenThirtyNinety() {
        var service = service(List.of(), 0, new AdminInquiryStatsPort.Pending(null, 0));
        for (int days : new int[] {0, 1, 10, 31, 91, -7}) {
            assertThatThrownBy(() -> service.stats(days)).isInstanceOf(BusinessException.class);
        }
        for (int days : new int[] {7, 30, 90}) {
            assertThat(service.stats(days).days()).isEqualTo(days);
        }
    }

    @Test
    void readsKoreanCalendarDaysIncludingTodayAndFillsEmptyDays() {
        InquiryStats stats = service(List.of(), 0, new AdminInquiryStatsPort.Pending(null, 0)).stats(7);

        assertThat(stats.from()).isEqualTo(LocalDate.parse("2026-12-02"));
        assertThat(stats.to()).isEqualTo(LocalDate.parse("2026-12-08"));
        assertThat(stats.daily()).hasSize(7);
        assertThat(stats.daily()).allSatisfy(day -> assertThat(day.byType()).isEmpty());
        // 한국 시간 12월 2일 0시부터 12월 9일 0시 전까지
        assertThat(capturedFrom.toInstant()).isEqualTo(Instant.parse("2026-12-01T15:00:00Z"));
        assertThat(capturedTo.toInstant()).isEqualTo(Instant.parse("2026-12-08T15:00:00Z"));
        assertThat(capturedStaleBefore.toInstant()).isEqualTo(Instant.parse("2026-12-05T03:00:00Z"));
    }

    @Test
    void totalsStatusDailyAndAdminsAreBuiltFromTheSameRows() {
        var stats = service(List.of(
                bucket("2026-12-07", InquiryType.PAYMENT, InquiryStatus.RESOLVED, "관리자A", 2, 7200),
                bucket("2026-12-07", InquiryType.PAYMENT, InquiryStatus.PENDING, null, 1, 0),
                bucket("2026-12-08", InquiryType.ACCOUNT, InquiryStatus.RESOLVED, "관리자B", 1, 3600),
                bucket("2026-12-08", InquiryType.OTHER, InquiryStatus.CANCELLED, null, 1, 0)),
                3, new AdminInquiryStatsPort.Pending(OffsetDateTime.parse("2026-12-03T00:00:00+09:00"), 1)).stats(7);

        assertThat(stats.total()).isEqualTo(5);
        assertThat(stats.previousTotal()).isEqualTo(3);
        assertThat(stats.status()).isEqualTo(new InquiryStats.StatusCount(1, 3, 1));
        assertThat(stats.byType()).extracting(InquiryStats.TypeStat::type).containsExactly(InquiryType.values());
        assertThat(stats.byType()).extracting(InquiryStats.TypeStat::count).containsExactly(1L, 0L, 0L, 3L, 1L);
        long dailySum = stats.daily().stream().flatMap(d -> d.byType().values().stream()).mapToLong(Long::longValue).sum();
        assertThat(dailySum).isEqualTo(stats.total());
        assertThat(stats.byType().stream().mapToLong(InquiryStats.TypeStat::count).sum()).isEqualTo(stats.total());
        // 처리 완료 3건의 처리 시간 합 10,800초는 평균 60분
        assertThat(stats.avgResolveMinutes()).isEqualTo(60.0);
        assertThat(stats.byAdmin()).containsExactly(new InquiryStats.AdminCount("관리자A", 2),
                new InquiryStats.AdminCount("관리자B", 1));
        assertThat(stats.byAdmin().stream().mapToLong(InquiryStats.AdminCount::resolved).sum())
                .isEqualTo(stats.status().resolved());
        assertThat(stats.staleCount()).isEqualTo(1);
        assertThat(stats.oldestPendingAt()).isNotNull();
    }

    @Test
    void noResolvedInquiriesMeansNullAverageAndEmptyAdmins() {
        var stats = service(List.of(bucket("2026-12-08", InquiryType.PLACE, InquiryStatus.PENDING, null, 2, 0)), 0,
                new AdminInquiryStatsPort.Pending(null, 0)).stats(30);

        assertThat(stats.avgResolveMinutes()).isNull();
        assertThat(stats.byAdmin()).isEmpty();
        assertThat(stats.oldestPendingAt()).isNull();
        assertThat(stats.daily()).hasSize(30);
        assertThat(stats.resolveTimes()).isEqualTo(new InquiryStats.ResolveTimes(0, 0, 0, 0));
        assertThat(stats.heatmap()).hasSize(7).allSatisfy(row -> assertThat(row).hasSize(24));
        assertThat(stats.heatmap().stream().flatMap(List::stream).mapToLong(Long::longValue).sum()).isEqualTo(stats.total());
    }

    @Test
    void classifiesExactResolveTimeBoundariesAndOneSecondOver() {
        var rows = List.of(3600, 3601, 86400, 86401, 259200, 259201).stream()
                .map(seconds -> bucket("2026-12-08", InquiryType.OTHER, InquiryStatus.RESOLVED, "관리자", 1, seconds))
                .toList();
        var result = service(rows, 0, new AdminInquiryStatsPort.Pending(null, 0)).stats(7);
        assertThat(result.resolveTimes()).isEqualTo(new InquiryStats.ResolveTimes(1, 2, 2, 1));
        assertThat(result.resolveTimes().within1h() + result.resolveTimes().within1d()
                + result.resolveTimes().within3d() + result.resolveTimes().over3d()).isEqualTo(result.status().resolved());
        assertThat(result.heatmap().stream().flatMap(List::stream).mapToLong(Long::longValue).sum()).isEqualTo(result.total());
    }

    @Test
    void unknownAdminSortsLastAndTiesBreakByName() {
        var stats = service(List.of(
                bucket("2026-12-08", InquiryType.OTHER, InquiryStatus.RESOLVED, null, 2, 120),
                bucket("2026-12-08", InquiryType.OTHER, InquiryStatus.RESOLVED, "나", 2, 120),
                bucket("2026-12-08", InquiryType.OTHER, InquiryStatus.RESOLVED, "가", 2, 120)), 0,
                new AdminInquiryStatsPort.Pending(null, 0)).stats(7);

        assertThat(stats.byAdmin()).extracting(InquiryStats.AdminCount::adminName).containsExactly("가", "나", null);
    }

    @Test
    void buildsPerTypeDetailsAndMemberCounts() {
        Map<InquiryType, Long> previous = new EnumMap<>(InquiryType.class);
        previous.put(InquiryType.PAYMENT, 1L);
        previous.put(InquiryType.PLACE, 4L);
        var stats = service(List.of(
                bucket("2026-12-07", InquiryType.PAYMENT, InquiryStatus.RESOLVED, "관리자A", 2, 7200),
                bucket("2026-12-07", InquiryType.PAYMENT, InquiryStatus.PENDING, null, 1, 0),
                bucket("2026-12-08", InquiryType.PAYMENT, InquiryStatus.CANCELLED, null, 1, 0),
                bucket("2026-12-08", InquiryType.ACCOUNT, InquiryStatus.RESOLVED, "관리자B", 1, 600)),
                previous, new AdminInquiryStatsPort.Pending(null, 0), new AdminInquiryStatsPort.Members(4, 1)).stats(7);

        assertThat(stats.previousTotal()).isEqualTo(5);
        var payment = stats.byType().stream().filter(t -> t.type() == InquiryType.PAYMENT).findFirst().orElseThrow();
        assertThat(payment.count()).isEqualTo(4);
        assertThat(payment.previousCount()).isEqualTo(1);
        assertThat(payment.resolved()).isEqualTo(2);
        assertThat(payment.pending()).isEqualTo(1);
        assertThat(payment.cancelled()).isEqualTo(1);
        // 결제 2건의 처리 시간 합 7,200초는 평균 60분
        assertThat(payment.avgResolveMinutes()).isEqualTo(60.0);
        var account = stats.byType().stream().filter(t -> t.type() == InquiryType.ACCOUNT).findFirst().orElseThrow();
        assertThat(account.avgResolveMinutes()).isEqualTo(10.0);
        var place = stats.byType().stream().filter(t -> t.type() == InquiryType.PLACE).findFirst().orElseThrow();
        assertThat(place.count()).isZero();
        assertThat(place.previousCount()).isEqualTo(4);
        assertThat(place.avgResolveMinutes()).isNull();
        // 유형마다 처리 완료 + 접수 중 + 취소가 그 유형의 접수 수와 같음
        assertThat(stats.byType()).allSatisfy(t -> assertThat(t.resolved() + t.pending() + t.cancelled()).isEqualTo(t.count()));
        assertThat(stats.members()).isEqualTo(new InquiryStats.MemberCount(4, 1));
    }
}
