package com.pickong.plan.adapter.in.web.response;

import com.pickong.plan.application.dto.PlanItemResult;
import com.pickong.plan.application.dto.PlanPlace;
import com.pickong.plan.application.dto.PlanResult;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 일정. 프론트 PlanDto와 같은 필드입니다.
 *
 * @param id     일정 공개 id
 * @param date   YYYY-MM-DD
 * @param region 없으면 빈 문자열 (프론트 PlanDto.region은 string)
 * @param items  방문 순서대로
 */
public record PlanResponse(
        String id,
        String title,
        String date,
        String region,
        String memo,
        String status,
        List<ItemResponse> items) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public static PlanResponse from(PlanResult plan) {
        return new PlanResponse(
                plan.publicId().toString(),
                plan.title(),
                plan.date().toString(),
                plan.region() == null ? "" : plan.region(),
                plan.memo(),
                plan.status().name(),
                plan.items().stream().map(ItemResponse::from).toList());
    }

    /**
     * 일정 장소. 프론트 PlanItemDto와 같은 필드입니다.
     *
     * @param id        항목 id. 본인만 쓰는 값이라 내부 id를 문자열로 보냅니다
     * @param fixedTime HH:mm 또는 null
     */
    public record ItemResponse(String id, PlaceResponse place, String fixedTime, boolean visited) {

        private static ItemResponse from(PlanItemResult item) {
            return new ItemResponse(
                    String.valueOf(item.id()),
                    PlaceResponse.from(item.place()),
                    item.fixedTime() == null ? null : item.fixedTime().format(TIME),
                    item.visited());
        }
    }

    /**
     * 장소. 프론트 PlaceDto와 같은 필드입니다.
     *
     * @param id            장소 공개 id
     * @param businessHours 영업시간을 아직 수집하지 않아 항상 null입니다.
     */
    public record PlaceResponse(
            String id,
            String name,
            String address,
            String region,
            double lat,
            double lng,
            String category,
            boolean isCustom,
            String visibility,
            String description,
            String imageUrl,
            Object businessHours) {

        private static final String CUSTOM = "CUSTOM";

        private static PlaceResponse from(PlanPlace place) {
            return new PlaceResponse(
                    place.publicId().toString(),
                    place.name(),
                    place.address(),
                    place.region(),
                    place.latitude(),
                    place.longitude(),
                    place.category(),
                    CUSTOM.equals(place.sourceType()),
                    place.visibility(),
                    place.description(),
                    place.imageUrl(),
                    null);
        }
    }
}
