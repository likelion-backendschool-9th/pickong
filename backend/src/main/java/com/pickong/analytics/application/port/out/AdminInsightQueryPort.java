package com.pickong.analytics.application.port.out;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface AdminInsightQueryPort {

    WithdrawalStats withdrawals();

    ContentPerformance contentPerformance();

    /** 게시물별 첫 사진의 storage key. 사진이 없는 게시물은 빠짐 */
    Map<UUID, String> coverPhotoKeys(List<UUID> feedIds);
}
