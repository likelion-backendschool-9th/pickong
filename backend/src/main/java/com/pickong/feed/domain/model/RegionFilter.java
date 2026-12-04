package com.pickong.feed.domain.model;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * 추천 탭 지역 필터 (#122). 값은 장소에 저장하는 지역 이름("서울특별시 마포구")이거나 그 앞부분("경기도 수원시", "경기도")
 * 비어 있으면 필터 없음
 */
public record RegionFilter(List<String> regions) {

    public static final int MAX_REGIONS = 20;

    private static final Set<String> PROVINCES = Set.of(
            "서울특별시", "부산광역시", "대구광역시", "인천광역시", "광주광역시", "대전광역시", "울산광역시", "세종특별자치시",
            "경기도", "강원특별자치도", "충청북도", "충청남도", "전북특별자치도", "전라남도", "경상북도", "경상남도",
            "제주특별자치도");

    /**
     * 쉼표로 이은 요청 값을 읽음. 1. 빈 값과 중복을 뺌 -> 2. 20개 초과면 400 -> 3. 시/도 이름으로 시작하지 않으면 400
     */
    public static RegionFilter parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new RegionFilter(List.of());
        }
        List<String> regions = Arrays.stream(raw.split(","))
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
        if (regions.size() > MAX_REGIONS
                || !regions.stream().allMatch(value -> PROVINCES.contains(value.split(" ", 2)[0]))) {
            throw new BusinessException(FeedErrorCode.FEED_INVALID_REGION);
        }
        return new RegionFilter(regions);
    }

    public boolean isEmpty() {
        return regions.isEmpty();
    }

    /** SQL에 넘기는 값. 지역 이름에는 쉼표가 없음 */
    public String joined() {
        return String.join(",", regions);
    }
}
