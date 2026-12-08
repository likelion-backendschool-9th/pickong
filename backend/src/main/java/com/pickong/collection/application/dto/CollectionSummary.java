package com.pickong.collection.application.dto;

import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.common.domain.Visibility;
import java.util.UUID;

/**
 * 컬렉션 카드에 필요한 값 (목록 · 생성 · 수정 · 상세 공통).
 *
 * @param coverImageUrl 표지. 보는 사람이 볼 수 있는 첫 장소의 사진, 없으면 null (직접 고른 표지는 표지 지정 작업에서)
 * @param pinColor      지도 핀 색 (LIME · GREEN · BROWN)
 * @param listed        탐색 화면 노출 여부 (is_listed)
 * @param pinIcon       지도 핀 아이콘 이름. 없으면 null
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
        Integer price,
        boolean listed,
        String pinIcon,
        CollectionSaleStatus saleStatus,
        CollectionStats stats) {
    public CollectionSummary withPreview(CollectionPreview preview) {
        return new CollectionSummary(publicId, title, description, preview.coverImageUrl(), visibility, pinColor,
                preview.places().size() + preview.lockedPlaceCount(), price, listed, pinIcon, saleStatus, stats);
    }
}
