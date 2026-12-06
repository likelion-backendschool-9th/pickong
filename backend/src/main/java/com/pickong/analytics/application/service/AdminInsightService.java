package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.in.AdminInsightQueryUseCase;
import com.pickong.analytics.application.port.out.AdminInsightQueryPort;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminInsightService implements AdminInsightQueryUseCase {

    private final AdminInsightQueryPort reports;

    private final MediaDownloadUseCase media;

    public AdminInsightService(AdminInsightQueryPort reports, MediaDownloadUseCase media) {
        this.reports = reports;
        this.media = media;
    }

    @Override
    public WithdrawalStats withdrawals() {
        return reports.withdrawals();
    }

    @Override
    public ContentPerformance contentPerformance() {
        ContentPerformance result = reports.contentPerformance();
        // 게시물 사진은 비공개라 서명 주소로 바꿈. 여기 오는 게시물은 모두에게 공개된 것뿐
        Map<UUID, String> keys = reports.coverPhotoKeys(result.feeds().stream().map(ContentPerformance.TopFeed::id).toList());
        Map<String, String> urls = keys.isEmpty() ? Map.of() : media.feedPhotoUrls(keys.values());
        return new ContentPerformance(result.feeds().stream()
                .map(feed -> feed.withImageUrl(keys.containsKey(feed.id()) ? urls.get(keys.get(feed.id())) : null)).toList(),
                result.places(), result.regions(), result.authors());
    }
}
