package com.pickong.plan.domain.model;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 일정에 넣은 장소 하나. Plan 애그리거트 안에서만 바꿉니다. 같은 일정에 같은 장소는 한 번만 들어갑니다.
 * <p>fixedTime이 null이면 순서만 정한 곳이고, extra는 일정에 없었지만 방문 기록에서 추가한 곳입니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class PlanItem {

    /** 아직 저장하지 않은 새 항목이면 null */
    private Long id;
    private long placeId;
    private int sortOrder;
    private LocalTime fixedTime;
    private boolean visited;
    private OffsetDateTime visitedAt;
    private boolean extra;

    static PlanItem planned(long placeId, LocalTime fixedTime) {
        return PlanItem.builder().placeId(placeId).fixedTime(fixedTime).build();
    }

    /** 방문 기록에서 추가한 곳. 추가한 곳은 다녀온 곳입니다. */
    static PlanItem extraVisited(long placeId, OffsetDateTime now) {
        return PlanItem.builder().placeId(placeId).visited(true).visitedAt(now).extra(true).build();
    }

    void changeFixedTime(LocalTime fixedTime) {
        this.fixedTime = fixedTime;
    }

    void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    /** @return 이번에 처음 다녀온 곳으로 바뀌었으면 true */
    boolean markVisited(OffsetDateTime now) {
        if (visited) {
            return false;
        }
        visited = true;
        visitedAt = now;
        return true;
    }

    void markNotVisited() {
        visited = false;
        visitedAt = null;
    }
}
