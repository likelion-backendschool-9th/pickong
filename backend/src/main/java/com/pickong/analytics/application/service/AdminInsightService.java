package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.in.AdminInsightQueryUseCase;
import com.pickong.analytics.application.port.out.AdminInsightQueryPort;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminInsightService implements AdminInsightQueryUseCase {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final Set<Integer> PERIODS = Set.of(0, 7, 30, 90);
    private static final Set<Integer> LIMITS = Set.of(10, 100);

    private final AdminInsightQueryPort reports;

    private final MediaDownloadUseCase media;

    private final Clock clock;

    public AdminInsightService(AdminInsightQueryPort reports, MediaDownloadUseCase media, Clock clock) {
        this.reports = reports;
        this.media = media;
        this.clock = clock;
    }

    @Override
    public WithdrawalStats withdrawals() {
        return reports.withdrawals();
    }

    @Override
    public ContentPerformance contentPerformance(int days, int limit) {
        if (!PERIODS.contains(days) || !LIMITS.contains(limit)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        OffsetDateTime since = days == 0 ? null
                : LocalDate.ofInstant(clock.instant(), KOREA).minusDays(days - 1L).atStartOfDay(KOREA).toOffsetDateTime();
        ContentPerformance result = reports.contentPerformance(since, limit);
        // 게시물 사진은 비공개라 서명 주소로 바꿈. 여기 오는 게시물은 모두에게 공개된 것뿐
        Map<UUID, String> keys = reports.coverPhotoKeys(result.feeds().stream().map(ContentPerformance.TopFeed::id).toList());
        Map<String, String> urls = keys.isEmpty() ? Map.of() : media.feedPhotoUrls(keys.values());
        return new ContentPerformance(result.feeds().stream()
                .map(feed -> feed.withImageUrl(keys.containsKey(feed.id()) ? urls.get(keys.get(feed.id())) : null)).toList(),
                result.places(), result.regions(), result.authors(), new ContentPerformance.Applied(days, limit));
    }
}
