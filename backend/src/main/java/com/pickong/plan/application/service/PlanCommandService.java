package com.pickong.plan.application.service;

import com.pickong.common.domain.GeoPoint;
import com.pickong.common.error.BusinessException;
import com.pickong.place.application.port.in.PlaceLinkUseCase;
import com.pickong.plan.application.dto.CreatePlanCommand;
import com.pickong.plan.application.dto.PlanItemInput;
import com.pickong.plan.application.dto.PlanItemResult;
import com.pickong.plan.application.dto.PlanResult;
import com.pickong.plan.application.dto.RecordVisitsCommand;
import com.pickong.plan.application.dto.SavedRouteLeg;
import com.pickong.plan.application.dto.UpdatePlanCommand;
import com.pickong.plan.application.dto.VisitInput;
import com.pickong.plan.application.port.in.PlanCommandUseCase;
import com.pickong.plan.application.port.out.PlanPersistencePort;
import com.pickong.plan.application.port.out.PlanQueryPort;
import com.pickong.plan.application.port.out.PlanRouteLegPort;
import com.pickong.plan.application.port.out.PlanRouteUsagePort;
import com.pickong.plan.domain.PlanErrorCode;
import com.pickong.plan.domain.event.PlanDateChangedEvent;
import com.pickong.plan.domain.model.Plan;
import com.pickong.plan.domain.model.PlanItem;
import com.pickong.plan.domain.vo.PlanItemDraft;
import com.pickong.plan.domain.vo.PlanStatus;
import com.pickong.plan.domain.vo.VisitDraft;
import com.pickong.route.application.dto.TravelLegResult;
import com.pickong.route.application.port.in.TravelTimeQueryUseCase;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 일정 만들기 · 고치기 · 삭제 · 방문 기록.
 * <p>장소는 공개 장소이거나 내가 만든 장소만 넣을 수 있습니다 (plan → place, PlaceLinkUseCase).
 * 방문 기록에서 처음 다녀온 곳이 된 장소는 내 지도에 저장된 경우 '방문 완료'로 바꿉니다 (plan → savedplace).
 * 일정에서 빼도 내 지도의 방문 표시는 되돌리지 않습니다 (내 지도에서 직접 취소).
 * 날짜를 바꾸면 같은 트랜잭션에서 {@link PlanDateChangedEvent}를 발행해 이 일정의 일정 알림을 지우게 합니다 (#495, plan → notification).
 */
@Service
@Transactional
public class PlanCommandService implements PlanCommandUseCase {

    private final PlanPersistencePort planPersistencePort;
    private final PlanQueryPort planQueryPort;
    private final PlaceLinkUseCase placeLinkUseCase;
    private final SavedPlaceCommandUseCase savedPlaceCommandUseCase;
    private final PlanRouteUsagePort routeUsagePort;
    private final PlanRouteLegPort routeLegPort;
    private final TravelTimeQueryUseCase travelTimes;
    private final PlanRouteProperties routeProperties;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public PlanCommandService(PlanPersistencePort planPersistencePort, PlanQueryPort planQueryPort,
            PlaceLinkUseCase placeLinkUseCase, SavedPlaceCommandUseCase savedPlaceCommandUseCase,
            PlanRouteUsagePort routeUsagePort, PlanRouteLegPort routeLegPort, TravelTimeQueryUseCase travelTimes,
            PlanRouteProperties routeProperties, ApplicationEventPublisher events, Clock clock) {
        this.planPersistencePort = planPersistencePort;
        this.routeUsagePort = routeUsagePort;
        this.routeLegPort = routeLegPort;
        this.travelTimes = travelTimes;
        this.routeProperties = routeProperties;
        this.events = events;
        this.planQueryPort = planQueryPort;
        this.placeLinkUseCase = placeLinkUseCase;
        this.savedPlaceCommandUseCase = savedPlaceCommandUseCase;
        this.clock = clock;
    }

    @Override
    public PlanResult create(CreatePlanCommand command) {
        List<PlanItemDraft> drafts = drafts(command.userId(), command.items() == null ? List.of() : command.items());
        Plan plan = planPersistencePort.create(Plan.create(command.userId(), command.title(), PlanInputs.date(command.date()),
                command.region(), command.memo(), drafts, now()));
        return reload(command.userId(), plan.getPublicId());
    }

    @Override
    public PlanResult update(UpdatePlanCommand command) {
        // 1. 입력 형식부터 확인 (일정을 잠그기 전에)
        PlanStatus status = command.status() == null ? null : PlanInputs.status(command.status());
        LocalDate date = command.date() == null ? null : PlanInputs.date(command.date());
        List<PlanItemDraft> drafts = command.items() == null ? null : drafts(command.userId(), command.items());

        // 2. 잠그고 읽기 → 내 것인지 → 바꾸기. 장소를 먼저 바꿔야 '계획 완료'의 빈 일정 확인이 새 목록 기준입니다.
        Plan plan = loadMineForUpdate(command.userId(), command.planId());
        OffsetDateTime now = now();
        if (command.title() != null) {
            plan.rename(command.title(), now);
        }
        boolean dateChanged = date != null && plan.changeDate(date, now);
        if (drafts != null) {
            plan.replaceItems(drafts, now);
        }
        if (status != null) {
            plan.changeStatus(status, now);
        }
        planPersistencePort.update(plan);
        if (dateChanged) {
            events.publishEvent(new PlanDateChangedEvent(plan.getUserId(), plan.getId()));
        }
        if (drafts != null) {
            saveWalkedLegs(plan.getId(), reload(command.userId(), plan.getPublicId()), now);
        }
        return reload(command.userId(), plan.getPublicId());
    }

    /**
     * 저장한 순서의 이어지는 구간 중 실제 도보로 받아 둔 것(route 캐시)을 일정에 남깁니다(#418). 카카오를 새로 부르지 않습니다.
     * 더는 이어지지 않거나 만료된 구간은 지우고, 캐시에 없는 쌍의 기존 구간은 그대로 둡니다.
     * <p>
     * 저장 트랜잭션 안에서 부르므로 {@code TravelTimeQueryUseCase.legs}가 외부 API를 부르지 않는다는 전제(#416)에 기댑니다.
     * legs가 다시 외부를 부르게 바뀌면 이 호출을 트랜잭션 밖으로 옮겨야 합니다.
     */
    private void saveWalkedLegs(long planId, PlanResult saved, OffsetDateTime now) {
        List<PlanItemResult> items = saved.items();
        List<TravelLegResult> legs = travelTimes.legs(items.stream()
                .map(item -> new GeoPoint(item.place().latitude(), item.place().longitude()))
                .toList());
        List<SavedRouteLeg> walked = new ArrayList<>();
        for (int i = 0; i < legs.size(); i++) {
            TravelLegResult leg = legs.get(i);
            if (!leg.estimated()) {
                walked.add(new SavedRouteLeg(items.get(i).id(), items.get(i + 1).id(), leg.minutes(), leg.meters(), leg.path()));
            }
        }
        routeLegPort.sync(planId, items.stream().map(PlanItemResult::id).toList(), walked,
                now.plus(routeProperties.savedLegTtl()), now);
    }

    @Override
    public void delete(long userId, String planId) {
        Plan plan = loadMineForUpdate(userId, planId);
        planPersistencePort.delete(plan.getId());
    }

    @Override
    public PlanResult recordVisits(RecordVisitsCommand command) {
        List<VisitInput> items = command.items();
        if (items.size() > Plan.MAX_ITEMS) {
            throw new BusinessException(PlanErrorCode.TOO_MANY_PLAN_ITEMS);
        }
        List<UUID> placeIds = items.stream().map(item -> PlanInputs.placeId(item.placeId())).toList();
        List<Long> itemIds = items.stream().map(item -> PlanInputs.visitItemId(item.id())).toList();
        Map<UUID, Long> internal = resolve(command.userId(), placeIds);
        List<VisitDraft> drafts = IntStream.range(0, items.size())
                .mapToObj(i -> new VisitDraft(itemIds.get(i), internal.get(placeIds.get(i)), items.get(i).visited()))
                .toList();

        Plan plan = loadMineForUpdate(command.userId(), command.planId());
        List<Long> newlyVisited = plan.recordVisits(drafts, now());
        planPersistencePort.update(plan);
        savedPlaceCommandUseCase.markVisited(command.userId(), newlyVisited);
        return reload(command.userId(), plan.getPublicId());
    }

    /** 일정마다 잠그고 읽기 → 그 장소 항목 빼기(순서 다시 매김) → 반영. 도보 구간은 항목 FK CASCADE로 함께 지워집니다 */
    @Override
    public void removePlace(long placeId) {
        for (UUID planId : planPersistencePort.findPlanIdsWithPlace(placeId)) {
            planPersistencePort.findForUpdate(planId).ifPresent(plan -> {
                plan.dropItems(plan.getItems().stream()
                        .filter(item -> item.getPlaceId() == placeId)
                        .map(PlanItem::getId)
                        .collect(Collectors.toSet()));
                planPersistencePort.update(plan);
            });
        }
    }

    @Override
    public int deleteExpiredRouteLegs() {
        return routeLegPort.deleteExpired(now());
    }

    @Override
    public void deleteAllOf(long userId) {
        planPersistencePort.deleteAllOf(userId);
        routeUsagePort.deleteAllOf(userId);
    }

    /**
     * 남의 일정은 있다는 사실도 드러내지 않고 404입니다 (일정은 본인만 볼 수 있음).
     * 화면에 보이지 않게 된 항목은 여기서 빼서 고치는 규칙이 화면과 같은 목록을 기준으로 하고, 저장할 때 함께 지워집니다.
     */
    private Plan loadMineForUpdate(long userId, String planId) {
        Plan plan = planPersistencePort.findForUpdate(PlanInputs.planId(planId))
                .orElseThrow(() -> new BusinessException(PlanErrorCode.PLAN_NOT_FOUND));
        if (!plan.isOwnedBy(userId)) {
            throw new BusinessException(PlanErrorCode.PLAN_NOT_FOUND);
        }
        plan.dropItems(planQueryPort.findHiddenItemIds(plan.getId(), userId));
        return plan;
    }

    private List<PlanItemDraft> drafts(long userId, List<PlanItemInput> items) {
        if (items.size() > Plan.MAX_ITEMS) {
            throw new BusinessException(PlanErrorCode.TOO_MANY_PLAN_ITEMS);
        }
        List<UUID> placeIds = items.stream().map(item -> PlanInputs.placeId(item.placeId())).toList();
        Map<UUID, Long> internal = resolve(userId, placeIds);
        return IntStream.range(0, items.size())
                .mapToObj(i -> new PlanItemDraft(PlanInputs.existingItemId(items.get(i).id()),
                        internal.get(placeIds.get(i)), PlanInputs.fixedTime(items.get(i).fixedTime())))
                .toList();
    }

    /** 하나라도 넣을 수 없는 장소면 전부 404 PLACE_NOT_FOUND (place 모듈) */
    private Map<UUID, Long> resolve(long userId, List<UUID> placeIds) {
        Set<UUID> distinct = new LinkedHashSet<>(placeIds);
        return distinct.isEmpty() ? Map.of() : placeLinkUseCase.resolveLinkable(userId, distinct);
    }

    private PlanResult reload(long userId, UUID publicId) {
        return planQueryPort.findByUserIdAndPublicId(userId, publicId)
                .orElseThrow(() -> new IllegalStateException("방금 저장한 일정을 읽지 못했습니다: " + publicId));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
