package com.pickong.collection.adapter.in.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pickong.collection.application.dto.CollectionDetailResult;
import com.pickong.collection.application.dto.CollectionPlaceItem;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.common.domain.Visibility;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * 컬렉션 상세. 프론트 CollectionDetailDto(= CollectionDto + places + lockedPlaceCount)와 같은 모양입니다.
 * 카드 항목은 {@link CollectionResponse}와 같고, 상세에만 있는 항목이 뒤에 붙습니다.
 *
 * @param places           보여 줄 장소 (PlaceDto + savedByMe). 잠긴 유료 컬렉션이면 앞 2곳만
 * @param lockedPlaceCount 잠겨서 보여 주지 않은 장소 수
 */
public record CollectionDetailResponse(
        UUID id,
        CollectionResponse.Owner owner,
        String title,
        String description,
        String coverImageUrl,
        Visibility visibility,
        String pinColor,
        String pinIcon,
        boolean isListed,
        int placeCount,
        boolean isMine,
        Integer price,
        boolean isPurchased,
        @JsonInclude(JsonInclude.Include.ALWAYS) Long purchaseId,
        CollectionSaleStatus saleStatus,
        boolean canPurchase,
        boolean isLocked,
        List<PlaceResponse> places,
        int lockedPlaceCount,
        @JsonInclude(JsonInclude.Include.ALWAYS) BigDecimal ratingAverage,
        int ratingCount,
        long salesCount,
        @JsonInclude(JsonInclude.Include.ALWAYS) Integer myRating) {

    /**
     * 프론트 PlaceDto + savedByMe.
     *
     * @param businessHours 영업시간을 아직 수집하지 않아 항상 null (저장 장소 응답과 같음)
     */
    public record PlaceResponse(
            UUID id,
            String name,
            String address,
            String region,
            double lat,
            double lng,
            String category,
            boolean isCustom,
            Visibility visibility,
            String description,
            String imageUrl,
            Object businessHours,
            boolean savedByMe) {

        static PlaceResponse from(CollectionPlaceItem p) {
            return new PlaceResponse(p.publicId(), p.name(), p.address(), p.region(), p.lat(), p.lng(), p.category(),
                    p.custom(), p.visibility(), p.description(), p.imageUrl(), null, p.savedByMe());
        }
    }

    public static CollectionDetailResponse from(CollectionDetailResult result) {
        CollectionResponse card = CollectionResponse.of(result.collection(), result.owner(), result.mine());
        CollectionSummary c = result.collection();
        Long purchaseId = result.activePurchaseId();
        return new CollectionDetailResponse(card.id(), card.owner(), c.title(), c.description(), c.coverImageUrl(),
                c.visibility(), c.pinColor(), c.pinIcon(), c.listed(), c.placeCount(), card.isMine(), c.price(),
                purchaseId != null, purchaseId, c.saleStatus(), result.canPurchase(), card.isLocked(),
                result.places().stream().map(PlaceResponse::from).toList(),
                result.lockedPlaceCount(), card.ratingAverage(), card.ratingCount(), card.salesCount(),
                result.myRating());
    }
}
