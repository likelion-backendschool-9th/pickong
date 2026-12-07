package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.InflowReport;
import com.pickong.analytics.application.dto.RetentionReport;
import com.pickong.analytics.application.port.in.TrafficQueryUseCase;
import com.pickong.analytics.application.port.out.TrafficQueryPort;
import com.pickong.analytics.application.port.out.TrafficQueryPort.CohortSize;
import com.pickong.analytics.application.port.out.TrafficQueryPort.CohortWeek;
import com.pickong.analytics.application.port.out.TrafficQueryPort.DaySource;
import com.pickong.analytics.application.port.out.TrafficQueryPort.SourceCount;
import com.pickong.analytics.application.port.out.TrafficQueryPort.VisitSplit;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TrafficQueryService implements TrafficQueryUseCase {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final Set<Integer> PERIODS = Set.of(7, 30, 90);
    private static final int COHORTS = 8;
    private static final String DIRECT = "";

    private final TrafficQueryPort traffic;
    private final Clock clock;

    public TrafficQueryService(TrafficQueryPort traffic, Clock clock) {
        this.traffic = traffic;
        this.clock = clock;
    }

    @Override
    public InflowReport inflow(int days) {
        if (!PERIODS.contains(days)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        LocalDate today = today();
        LocalDate from = today.minusDays(days - 1L);
        LocalDate previousTo = from.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(days - 1L);
        Map<String, long[]> bySource = new HashMap<>();
        for (SourceCount row : traffic.visitorsByFirstSource(from, today)) {
            add(bySource, row.source(), 0, row.count());
        }
        long signups = 0;
        for (SourceCount row : traffic.signupsByFirstSource(from, today)) {
            add(bySource, row.source(), 1, row.count());
            signups += row.count();
        }
        long previousVisitors = 0;
        for (SourceCount row : traffic.visitorsByFirstSource(previousFrom, previousTo)) {
            add(bySource, row.source(), 2, row.count());
            previousVisitors += row.count();
        }
        long previousSignups = traffic.signupsByFirstSource(previousFrom, previousTo).stream()
                .mapToLong(SourceCount::count).sum();
        List<InflowReport.Source> sources = bySource.entrySet().stream()
                .filter(entry -> entry.getValue()[0] > 0 || entry.getValue()[1] > 0 || entry.getValue()[2] > 0)
                .map(entry -> new InflowReport.Source(entry.getKey(), entry.getValue()[0], entry.getValue()[1],
                        entry.getValue()[2]))
                .sorted(Comparator.comparingLong(InflowReport.Source::visitors).reversed()
                        .thenComparing(Comparator.comparingLong(InflowReport.Source::signups).reversed())
                        .thenComparing(InflowReport.Source::source, Comparator.nullsFirst(String::compareTo)))
                .toList();
        long visitors = sources.stream().mapToLong(InflowReport.Source::visitors).sum();
        return new InflowReport(days, from, today, OffsetDateTime.now(clock), visitors, previousVisitors, signups,
                previousSignups, sources, daily(from, today));
    }

    @Override
    public RetentionReport retention() {
        LocalDate today = today();
        LocalDate asOf = today.minusDays(1);
        LocalDate mauFrom = asOf.minusDays(29);
        var active = traffic.activeMembers(mauFrom, asOf.minusDays(6), asOf);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate oldest = monday.minusWeeks(COHORTS - 1L);
        Map<LocalDate, Long> sizes = new HashMap<>();
        for (CohortSize row : traffic.cohortSizes(oldest, today)) {
            sizes.put(row.weekStart(), row.size());
        }
        Map<LocalDate, Map<Integer, Long>> kept = new HashMap<>();
        for (CohortWeek row : traffic.cohortRetained(oldest, today, asOf)) {
            kept.computeIfAbsent(row.weekStart(), key -> new HashMap<>()).put(row.weekOffset(), row.retained());
        }
        List<RetentionReport.Cohort> cohorts = new ArrayList<>();
        for (int ago = COHORTS - 1; ago >= 0; ago--) {
            LocalDate start = monday.minusWeeks(ago);
            Map<Integer, Long> weeks = kept.getOrDefault(start, Map.of());
            List<Long> retained = new ArrayList<>();
            for (int offset = 1; !start.plusWeeks(offset).plusDays(6).isAfter(asOf); offset++) {
                retained.add(weeks.getOrDefault(offset, 0L));
            }
            cohorts.add(new RetentionReport.Cohort(start, sizes.getOrDefault(start, 0L), List.copyOf(retained)));
        }
        return new RetentionReport(OffsetDateTime.now(clock), asOf, active.dau(), active.wau(), active.mau(),
                split(mauFrom, asOf), List.copyOf(cohorts));
    }

    private List<InflowReport.Day> daily(LocalDate from, LocalDate to) {
        Map<LocalDate, Map<String, Long>> byDay = new HashMap<>();
        for (DaySource row : traffic.dailySources(from, to)) {
            byDay.computeIfAbsent(row.date(), key -> new HashMap<>())
                    .merge(row.source() == null ? DIRECT : row.source(), row.count(), Long::sum);
        }
        return from.datesUntil(to.plusDays(1)).map(day -> {
            Map<String, Long> sources = byDay.getOrDefault(day, Map.of());
            long visitors = sources.values().stream().mapToLong(Long::longValue).sum();
            return new InflowReport.Day(day, visitors, Map.copyOf(sources));
        }).toList();
    }

    private List<RetentionReport.Day> split(LocalDate from, LocalDate to) {
        Map<LocalDate, VisitSplit> byDay = new HashMap<>();
        for (VisitSplit row : traffic.visitSplit(from, to)) {
            byDay.put(row.date(), row);
        }
        return from.datesUntil(to.plusDays(1))
                .map(day -> {
                    VisitSplit row = byDay.get(day);
                    return row == null ? new RetentionReport.Day(day, 0, 0)
                            : new RetentionReport.Day(day, row.members(), row.guests());
                })
                .toList();
    }

    private static void add(Map<String, long[]> table, String source, int index, long amount) {
        table.computeIfAbsent(source, key -> new long[3])[index] += amount;
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), KOREA);
    }
}
