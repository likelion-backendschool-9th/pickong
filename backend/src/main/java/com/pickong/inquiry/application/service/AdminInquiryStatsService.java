package com.pickong.inquiry.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.inquiry.application.dto.InquiryStats;
import com.pickong.inquiry.application.dto.InquiryStats.AdminCount;
import com.pickong.inquiry.application.dto.InquiryStats.DailyCount;
import com.pickong.inquiry.application.dto.InquiryStats.StatusCount;
import com.pickong.inquiry.application.dto.InquiryStats.MemberCount;
import com.pickong.inquiry.application.dto.InquiryStats.ResolveTimes;
import com.pickong.inquiry.application.dto.InquiryStats.TypeStat;
import com.pickong.inquiry.application.port.in.AdminInquiryStatsUseCase;
import com.pickong.inquiry.application.port.out.AdminInquiryStatsPort;
import com.pickong.inquiry.application.port.out.AdminInquiryStatsPort.Bucket;
import com.pickong.inquiry.application.port.out.AdminInquiryStatsPort.Pending;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminInquiryStatsService implements AdminInquiryStatsUseCase {

    static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    static final List<Integer> ALLOWED_DAYS = List.of(7, 30, 90);
    /** 접수 중인 채로 이 일수가 지나면 밀린 문의. 화면의 STALE_DAYS와 같은 값 */
    static final int STALE_DAYS = 3;

    private final AdminInquiryStatsPort stats;
    private final Clock clock;

    public AdminInquiryStatsService(AdminInquiryStatsPort stats, Clock clock) {
        this.stats = stats;
        this.clock = clock;
    }

    @Override
    public InquiryStats stats(int days) {
        if (!ALLOWED_DAYS.contains(days)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        LocalDate today = now.atZoneSameInstant(KOREA).toLocalDate();
        LocalDate fromDate = today.minusDays(days - 1L);
        OffsetDateTime from = fromDate.atStartOfDay(KOREA).toOffsetDateTime();
        OffsetDateTime to = today.plusDays(1).atStartOfDay(KOREA).toOffsetDateTime();
        OffsetDateTime previousFrom = fromDate.minusDays(days).atStartOfDay(KOREA).toOffsetDateTime();

        // 총합, 유형, 상태, 일별, 관리자별을 같은 쿼리 결과에서 만들어 서로 어긋나지 않게 함
        Map<InquiryType, long[]> perType = new EnumMap<>(InquiryType.class);
        Map<LocalDate, Map<InquiryType, Long>> perDay = new HashMap<>();
        Map<String, Long> perAdmin = new HashMap<>();
        long pending = 0;
        long resolved = 0;
        long cancelled = 0;
        double resolveSeconds = 0;
        long[] times = new long[4];
        long[][] heatmap = new long[7][24];
        for (Bucket b : stats.buckets(from, to)) {
            heatmap[b.weekday() - 1][b.hour()] += b.count();
            // 유형별 [처리 완료, 접수 중, 취소, 처리 시간 초 합]
            long[] row = perType.computeIfAbsent(b.type(), t -> new long[4]);
            perDay.computeIfAbsent(b.date(), d -> new EnumMap<>(InquiryType.class)).merge(b.type(), b.count(), Long::sum);
            switch (b.status()) {
                case PENDING -> {
                    pending += b.count();
                    row[1] += b.count();
                }
                case CANCELLED -> {
                    cancelled += b.count();
                    row[2] += b.count();
                }
                case RESOLVED -> {
                    double seconds = b.durationSeconds();
                    int band = seconds <= 3600 ? 0 : seconds <= 86400 ? 1 : seconds <= 259200 ? 2 : 3;
                    times[band] += b.count();
                    resolved += b.count();
                    resolveSeconds += b.resolveSeconds();
                    row[0] += b.count();
                    row[3] += Math.round(b.resolveSeconds());
                    perAdmin.merge(b.adminName(), b.count(), Long::sum);
                }
            }
        }

        Map<InquiryType, Long> previous = stats.countsByType(previousFrom, from);
        List<TypeStat> byType = new ArrayList<>();
        for (InquiryType type : InquiryType.values()) {
            long[] row = perType.getOrDefault(type, new long[4]);
            Double average = row[0] == 0 ? null : row[3] / 60.0 / row[0];
            byType.add(new TypeStat(type, row[0] + row[1] + row[2], previous.getOrDefault(type, 0L), row[0], row[1],
                    row[2], average));
        }
        List<DailyCount> daily = new ArrayList<>();
        for (LocalDate date = fromDate; !date.isAfter(today); date = date.plusDays(1)) {
            daily.add(new DailyCount(date, perDay.getOrDefault(date, Map.of())));
        }
        List<AdminCount> byAdmin = perAdmin.entrySet().stream()
                .map(e -> new AdminCount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(AdminCount::resolved).reversed()
                        .thenComparing(AdminCount::adminName, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        Pending waiting = stats.pending(now.minusDays(STALE_DAYS));
        Double average = resolved == 0 ? null : resolveSeconds / 60.0 / resolved;
        var members = stats.members(from, to);
        List<List<Long>> heatmapRows = new ArrayList<>();
        for (long[] row : heatmap) {
            List<Long> cells = new ArrayList<>();
            for (long cell : row) cells.add(cell);
            heatmapRows.add(List.copyOf(cells));
        }

        return new InquiryStats(days, fromDate, today, now, pending + resolved + cancelled,
                previous.values().stream().mapToLong(Long::longValue).sum(), List.copyOf(byType), List.copyOf(daily),
                new StatusCount(pending, resolved, cancelled), average, waiting.oldest(), waiting.stale(), byAdmin,
                new MemberCount(members.inquirers(), members.repeat()),
                new ResolveTimes(times[0], times[1], times[2], times[3]), List.copyOf(heatmapRows));
    }
}
