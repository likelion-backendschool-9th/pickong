package com.pickong.collection.application.dto;

import com.pickong.common.domain.Visibility;
import java.util.UUID;

/**
 * 컬렉션 목록의 한 건 (카드에 필요한 값만).
 *
 * @param coverImageUrl 표지. 보는 사람이 볼 수 있는 첫 장소의 사진, 없으면 null (직접 고른 표지는 표지 지정 작업에서)
 * @param pinColor      지도 핀 색 (LIME · GREEN · BROWN)
 * @param price         가격(원). null이면 무료
 */
public record CollectionSummary(
        UUID publicId,
        String title,
        String description,
        String coverImageUrl,
        Visibility visibility,
        String pinColor,
        int placeCount,
        Integer price) {
}
