package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.UsageTrend;
import com.pickong.analytics.application.port.in.UsageTrendQueryUseCase;
import com.pickong.analytics.application.port.out.UsageTrendQueryPort;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.function.ToLongFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UsageTrendService implements UsageTrendQueryUseCase {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final Set<Integer> PERIODS = Set.of(7, 30, 90);

    private final UsageTrendQueryPort usage;
    private final Clock clock;

    public UsageTrendService(UsageTrendQueryPort usage, Clock clock) {
        this.usage = usage;
        this.clock = clock;
    }

    @Override
    public UsageTrend getTrend(int days) {
        if (!PERIODS.contains(days)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), KOREA);
        LocalDate from = today.minusDays(days - 1L);
        LocalDate previousFrom = from.minusDays(days);
        // 앞 기간과 이번 기간을 한 번에 읽어 반으로 나눔
        List<UsageTrend.Day> all = usage.daily(previousFrom, today);
        List<UsageTrend.Day> previous = all.subList(0, days);
        return new UsageTrend(days, List.copyOf(all.subList(days, all.size())),
                new UsageTrend.Totals(sum(previous, UsageTrend.Day::visitors), sum(previous, UsageTrend.Day::signups),
                        sum(previous, UsageTrend.Day::feeds), sum(previous, UsageTrend.Day::likes),
                        sum(previous, UsageTrend.Day::comments), sum(previous, UsageTrend.Day::feedBookmarks),
                        sum(previous, UsageTrend.Day::placeSaves)),
                usage.activation(from), usage.waiting(), usage.ai(previousFrom, from));
    }

    private static long sum(List<UsageTrend.Day> days, ToLongFunction<UsageTrend.Day> value) {
        return days.stream().mapToLong(value).sum();
    }
}
