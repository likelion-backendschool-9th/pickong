package com.pickong.analytics.application.port.out;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface AdminInsightQueryPort {

    WithdrawalStats withdrawals();

    /** since가 null이면 누적 수, 있으면 그 시각 이후만. limit은 네 목록의 상한입니다. applied는 채우지 않습니다. */
    ContentPerformance contentPerformance(OffsetDateTime since, int limit);

    /** 게시물별 첫 사진의 storage key. 사진이 없는 게시물은 빠짐 */
    Map<UUID, String> coverPhotoKeys(List<UUID> feedIds);
}
