package com.pickong.plan.domain.model;

import com.pickong.common.error.BusinessException;
import com.pickong.plan.domain.PlanErrorCode;
import com.pickong.plan.domain.vo.PlanItemDraft;
import com.pickong.plan.domain.vo.PlanStatus;
import com.pickong.plan.domain.vo.VisitDraft;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 일정 애그리거트 루트. 소유자, 날짜, 상태와 방문 장소(PlanItem) 목록.
 *
 * <p>상태 흐름 (frontend_blueprint 9.3)
 * <pre>
 * PLANNING ⇄ UPCOMING ─(방문 기록)→ DONE ─(방문 기록 다시)→ DONE
 * </pre>
 * 다녀온 일정(DONE)은 장소 목록 저장(PUT) · 상태 변경을 막고, 방문 기록을 다시 해서 바로잡습니다
 * (계획과 다르게 들른 곳 추가, 안 간 곳 빼기, 실제로 다닌 순서로 옮기기).
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Plan {

    public static final int MAX_TITLE_LENGTH = 40;
    public static final int MAX_REGION_LENGTH = 30;
    public static final int MAX_MEMO_LENGTH = 100;
    public static final int MAX_ITEMS = 30;

    private Long id;
    private UUID publicId;
    private long userId;
    private String title;
    private LocalDate planDate;
    private String region;
    private String memo;
    private PlanStatus status;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    /** 날짜를 마지막으로 바꾼 시각 (#495). 바꾼 적이 없으면 null */
    private OffsetDateTime dateChangedAt;
    @Builder.Default
    private List<PlanItem> items = new ArrayList<>();

    /** 새 일정은 '계획 중'으로 만들어집니다. */
    public static Plan create(long userId, String title, LocalDate planDate, String region, String memo,
            List<PlanItemDraft> drafts, OffsetDateTime now) {
        if (planDate == null) {
            throw new BusinessException(PlanErrorCode.INVALID_PLAN_DATE);
        }
        Plan plan = Plan.builder()
                .publicId(UUID.randomUUID())
                .userId(userId)
                .title(validTitle(title))
                .planDate(planDate)
                .region(optional(region, MAX_REGION_LENGTH, PlanErrorCode.PLAN_REGION_TOO_LONG))
                .memo(optional(memo, MAX_MEMO_LENGTH, PlanErrorCode.PLAN_MEMO_TOO_LONG))
                .status(PlanStatus.PLANNING)
                .createdAt(now)
                .updatedAt(now)
                .build();
        plan.items = plan.merge(drafts);
        return plan;
    }

    public List<PlanItem> getItems() {
        return List.copyOf(items);
    }

    public boolean isOwnedBy(long userId) {
        return this.userId == userId;
    }

    public void rename(String title, OffsetDateTime now) {
        this.title = validTitle(title);
        this.updatedAt = now;
    }

    /**
     * 날짜를 바꿉니다 (#495). 다녀온 일정(DONE)은 다녀온 날이 기록이라 바꿀 수 없습니다.
     *
     * @return 날짜가 실제로 바뀌었으면 true (같은 날짜면 아무것도 바꾸지 않고 false)
     */
    public boolean changeDate(LocalDate date, OffsetDateTime now) {
        if (date == null) {
            throw new BusinessException(PlanErrorCode.INVALID_PLAN_DATE);
        }
        ensureNotDone();
        if (date.equals(planDate)) {
            return false;
        }
        this.planDate = date;
        this.dateChangedAt = now;
        this.updatedAt = now;
        return true;
    }

    /**
     * 장소 목록을 통째로 바꿉니다 (순서 · 고정 시간 · 넣기 · 빼기).
     * 같은 id · 같은 장소인 항목은 그대로 두고(방문 여부 유지) 값만 바꾸며, 목록에 없는 항목은 빠집니다.
     */
    public void replaceItems(List<PlanItemDraft> drafts, OffsetDateTime now) {
        ensureNotDone();
        this.items = merge(drafts);
        this.updatedAt = now;
    }

    /** 계획 완료(UPCOMING) · 다시 수정(PLANNING). 다녀옴(DONE)은 방문 기록으로만 됩니다. */
    public void changeStatus(PlanStatus target, OffsetDateTime now) {
        if (target != PlanStatus.PLANNING && target != PlanStatus.UPCOMING) {
            throw new BusinessException(PlanErrorCode.INVALID_PLAN_STATUS);
        }
        ensureNotDone();
        if (target == PlanStatus.UPCOMING && items.isEmpty()) {
            throw new BusinessException(PlanErrorCode.EMPTY_PLAN);
        }
        this.status = target;
        this.updatedAt = now;
    }

    /**
     * 방문 기록. 처음 기록할 때와 다녀온 일정을 고칠 때 모두 씁니다. 끝나면 일정은 '다녀옴'입니다.
     * 기록한 뒤의 장소 목록을 순서대로 받습니다 (실제로 다닌 순서로 바꿀 수 있음).
     * <ul>
     *   <li>id가 있는 줄은 그 항목을 남기고 다녀왔는지를 바꿉니다. 다녀오지 않은 곳은 '안 간 곳'으로 남습니다</li>
     *   <li>목록에 없는 항목은 일정에서 빠집니다 (계획했지만 안 간 곳 빼기)</li>
     *   <li>id가 없는 줄은 일정에 없었지만 들른 곳이며, 다녀온 곳으로 넣습니다</li>
     * </ul>
     *
     * @return 이번 기록으로 처음 다녀온 곳이 된 장소 id (내 지도 '방문 완료'에 씀)
     */
    public List<Long> recordVisits(List<VisitDraft> drafts, OffsetDateTime now) {
        if (drafts.isEmpty()) {
            throw new BusinessException(PlanErrorCode.EMPTY_PLAN);
        }
        if (drafts.size() > MAX_ITEMS) {
            throw new BusinessException(PlanErrorCode.TOO_MANY_PLAN_ITEMS);
        }
        Set<Long> places = new HashSet<>();
        Set<Long> itemIds = new HashSet<>();
        for (VisitDraft draft : drafts) {
            if (!places.add(draft.placeId())) {
                throw new BusinessException(PlanErrorCode.DUPLICATE_PLAN_PLACE);
            }
            if (draft.itemId() != null && !itemIds.add(draft.itemId())) {
                throw new BusinessException(PlanErrorCode.PLAN_ITEM_NOT_FOUND);
            }
        }
        Map<Long, PlanItem> current = items.stream().filter(i -> i.getId() != null)
                .collect(Collectors.toMap(PlanItem::getId, Function.identity()));

        List<PlanItem> next = new ArrayList<>(drafts.size());
        List<Long> newlyVisited = new ArrayList<>();
        for (VisitDraft draft : drafts) {
            if (draft.itemId() == null) {
                next.add(PlanItem.extraVisited(draft.placeId(), now));
                newlyVisited.add(draft.placeId());
                continue;
            }
            PlanItem kept = current.get(draft.itemId());
            // 이 일정의 항목이 아니거나, id와 장소가 맞지 않으면 화면이 오래된 목록을 보낸 것
            if (kept == null || kept.getPlaceId() != draft.placeId()) {
                throw new BusinessException(PlanErrorCode.PLAN_ITEM_NOT_FOUND);
            }
            if (!draft.visited()) {
                kept.markNotVisited();
            } else if (kept.markVisited(now)) {
                newlyVisited.add(kept.getPlaceId());
            }
            next.add(kept);
        }
        renumber(next);
        this.items = next;
        this.status = PlanStatus.DONE;
        this.updatedAt = now;
        return newlyVisited;
    }

    private List<PlanItem> merge(List<PlanItemDraft> drafts) {
        if (drafts.size() > MAX_ITEMS) {
            throw new BusinessException(PlanErrorCode.TOO_MANY_PLAN_ITEMS);
        }
        Set<Long> places = new HashSet<>();
        for (PlanItemDraft draft : drafts) {
            if (!places.add(draft.placeId())) {
                throw new BusinessException(PlanErrorCode.DUPLICATE_PLAN_PLACE);
            }
        }
        Map<Long, PlanItem> current = items.stream().filter(i -> i.getId() != null)
                .collect(Collectors.toMap(PlanItem::getId, Function.identity()));
        List<PlanItem> next = new ArrayList<>(drafts.size());
        for (PlanItemDraft draft : drafts) {
            PlanItem kept = draft.itemId() == null ? null : current.get(draft.itemId());
            // id가 같아도 장소가 바뀌었으면 새 항목으로 봅니다 (방문 여부를 다른 장소로 옮기지 않음)
            if (kept != null && kept.getPlaceId() == draft.placeId()) {
                kept.changeFixedTime(draft.fixedTime());
                next.add(kept);
            } else {
                next.add(PlanItem.planned(draft.placeId(), draft.fixedTime()));
            }
        }
        renumber(next);
        return next;
    }

    /**
     * 화면에 보이지 않게 된 항목(장소가 지워졌거나 남의 비공개 장소가 됨)을 뺍니다. 고치기 전에 불러, 보이지 않는 항목이
     * 빈 일정 확인 · 개수 제한에 잡히거나 다녀온 일정에 영영 남지 않게 합니다. 남은 항목의 순서는 그대로 다시 매깁니다.
     */
    public void dropItems(Set<Long> itemIds) {
        if (itemIds.isEmpty()) {
            return;
        }
        List<PlanItem> next = new ArrayList<>(items.stream().filter(i -> !itemIds.contains(i.getId())).toList());
        renumber(next);
        this.items = next;
    }

    private void ensureNotDone() {
        if (status == PlanStatus.DONE) {
            throw new BusinessException(PlanErrorCode.PLAN_DONE);
        }
    }

    private static void renumber(List<PlanItem> items) {
        for (int i = 0; i < items.size(); i++) {
            items.get(i).changeSortOrder(i);
        }
    }

    private static String validTitle(String title) {
        String value = title == null ? "" : title.strip();
        if (value.isEmpty()) {
            throw new BusinessException(PlanErrorCode.PLAN_TITLE_REQUIRED);
        }
        if (value.length() > MAX_TITLE_LENGTH) {
            throw new BusinessException(PlanErrorCode.PLAN_TITLE_TOO_LONG);
        }
        return value;
    }

    /** 공백뿐이면 null. 앞뒤 공백은 지웁니다. */
    private static String optional(String value, int max, PlanErrorCode tooLong) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        if (stripped.length() > max) {
            throw new BusinessException(tooLong);
        }
        return stripped;
    }
}
