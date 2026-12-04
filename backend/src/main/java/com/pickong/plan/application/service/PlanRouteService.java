package com.pickong.plan.application.service;

import com.pickong.common.domain.GeoPoint;
import com.pickong.common.error.BusinessException;
import com.pickong.plan.application.dto.PlanItemResult;
import com.pickong.plan.application.dto.PlanResult;
import com.pickong.plan.application.dto.RouteLegResult;
import com.pickong.plan.application.dto.RouteLegsResult;
import com.pickong.plan.application.dto.RouteSuggestionResult;
import com.pickong.plan.application.dto.SavedRouteLeg;
import com.pickong.plan.application.port.in.PlanRouteUseCase;
import com.pickong.plan.application.port.out.PlanQueryPort;
import com.pickong.plan.application.port.out.PlanRouteUsagePort;
import com.pickong.plan.domain.PlanErrorCode;
import com.pickong.plan.domain.policy.VisitOrderOptimizer;
import com.pickong.plan.domain.vo.TravelTimeTable;
import com.pickong.route.application.dto.TravelLegResult;
import com.pickong.route.application.dto.TravelMatrixResult;
import com.pickong.route.application.port.in.TravelTimeQueryUseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/**
 * 동선 추천: ① 일정 조회(화면과 같은 기준, 보이지 않는 장소 제외) → ② 장소 좌표 → ③ route의 이동 시간 표
 * → ④ plan의 TravelTimeTable로 변환 → ⑤ VisitOrderOptimizer (backend_blueprint 5.1.1).
 * 지금 순서가 더 짧고 고정 시간 순서도 지키면 지금 순서를 그대로 돌려주고(improved=false),
 * 지금 순서가 고정 시간 순서를 어겼으면 더 길어지더라도 추천 순서를 돌려줍니다(improved=true).
 * 이동 시간은 외부 도보 길찾기(카카오)를 부를 수 있어 트랜잭션 없이 일정을 읽고 부릅니다(#405).
 * 새로 불러야 하는 쌍이 있을 때만 회원의 하루 횟수(기본 5번, 한국 시간)를 하나 쓰고(카카오 호출이 모두 실패하면 되돌림), 다 썼으면 부르지 않고
 * 캐시 · 어림값으로 추천한 뒤 walkingLimited로 알립니다(#416). 일정 · 장소는 바꾸지 않습니다.
 */
@Service
@EnableConfigurationProperties(PlanRouteProperties.class)
public class PlanRouteService implements PlanRouteUseCase {

    private static final ZoneId DAY_ZONE = ZoneId.of("Asia/Seoul");

    private final PlanQueryPort planQueryPort;
    private final TravelTimeQueryUseCase travelTimes;
    private final PlanRouteUsagePort usage;
    private final PlanRouteProperties properties;
    private final Clock clock;

    public PlanRouteService(PlanQueryPort planQueryPort, TravelTimeQueryUseCase travelTimes, PlanRouteUsagePort usage,
            PlanRouteProperties properties, Clock clock) {
        this.planQueryPort = planQueryPort;
        this.travelTimes = travelTimes;
        this.usage = usage;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public RouteSuggestionResult suggest(long userId, String planId) {
        List<PlanItemResult> items = load(userId, planId).items();
        List<Long> currentIds = items.stream().map(PlanItemResult::id).toList();

        List<GeoPoint> points = points(items);
        boolean needsCalls = travelTimes.walkingCallsNeeded(points) > 0;
        OffsetDateTime usedAt = needsCalls ? useToday(userId) : null;
        boolean allowed = usedAt != null;
        boolean limited = needsCalls && !allowed;
        TravelMatrixResult matrix = travelTimes.matrix(points, allowed);
        if (allowed && matrix.walkingAnswers() == 0) {
            // 카카오 장애 · 시간 초과로 하나도 받지 못했으면 오늘 횟수를 되돌립니다(실제 도보를 받은 추천만 셈).
            usage.cancel(userId, usedAt);
        }
        TravelTimeTable table = TravelTimeTable.of(matrix.minutes(), matrix.estimated());

        List<LocalTime> fixedTimes = items.stream().map(PlanItemResult::fixedTime).toList();
        List<Integer> current = IntStream.range(0, items.size()).boxed().toList();
        int currentMinutes = table.total(current);
        List<Integer> best = VisitOrderOptimizer.optimize(fixedTimes, table);
        int bestMinutes = table.total(best);
        // 지금 순서가 고정 시간 순서를 어겼으면, 이동이 더 길어지더라도 시간 순서를 지킨 추천을 돌려줍니다.
        if (VisitOrderOptimizer.respectsFixedTimes(fixedTimes, current) && bestMinutes >= currentMinutes) {
            return new RouteSuggestionResult(currentIds, currentMinutes, currentMinutes, false, table.estimated(), limited);
        }
        List<Long> bestIds = best.stream().map(index -> items.get(index).id()).toList();
        return new RouteSuggestionResult(bestIds, currentMinutes, bestMinutes, true, table.estimated(), limited);
    }

    @Override
    public RouteLegsResult legs(long userId, String planId, List<String> itemIds) {
        PlanResult plan = load(userId, planId);
        List<PlanItemResult> ordered = inOrder(plan.items(), itemIds);
        List<TravelLegResult> legs = travelTimes.legs(points(ordered));
        List<RouteLegResult> results = new ArrayList<>(legs.size());
        int total = 0;
        boolean estimated = false;
        for (int i = 0; i < legs.size(); i++) {
            long from = ordered.get(i).id();
            long to = ordered.get(i + 1).id();
            TravelLegResult leg = legs.get(i);
            Optional<SavedRouteLeg> saved = leg.estimated() ? savedLeg(plan, from, to) : Optional.empty();
            RouteLegResult result = saved
                    .map(s -> new RouteLegResult(from, to, s.minutes(), s.meters(), false, s.path()))
                    .orElseGet(() -> new RouteLegResult(from, to, leg.minutes(), leg.meters(), leg.estimated(), leg.path()));
            results.add(result);
            total += result.minutes();
            estimated |= result.estimated();
        }
        return new RouteLegsResult(results, total, estimated);
    }

    /** 오늘(한국 시간) 횟수를 하나 씁니다. 쓴 시각을 돌려주고(되돌릴 때 씀), 다 썼으면 null */
    private OffsetDateTime useToday(long userId) {
        // DB(timestamptz)는 마이크로초까지라, 되돌릴 때 같은 값으로 찾도록 맞춰 둡니다.
        OffsetDateTime now = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        OffsetDateTime startOfDay = LocalDate.now(clock.withZone(DAY_ZONE)).atStartOfDay(DAY_ZONE).toOffsetDateTime();
        return usage.tryUse(userId, startOfDay, now, properties.walkingDailyLimit()) ? now : null;
    }

    /** 서버 캐시가 비었을 때(재시작 등) 일정에 저장한 실제 도보 구간을 씁니다(#418). 저장 방향과 반대면 뒤집음 */
    private static Optional<SavedRouteLeg> savedLeg(PlanResult plan, long from, long to) {
        return plan.routeLegs().stream()
                .filter(leg -> (leg.fromItemId() == from && leg.toItemId() == to) || (leg.fromItemId() == to && leg.toItemId() == from))
                .findFirst()
                .map(leg -> leg.fromItemId() == from ? leg : leg.reversed());
    }

    private PlanResult load(long userId, String planId) {
        return planQueryPort.findByUserIdAndPublicId(userId, PlanInputs.planId(planId))
                .orElseThrow(() -> new BusinessException(PlanErrorCode.PLAN_NOT_FOUND));
    }

    /** 보낸 순서대로 항목을 늘어놓습니다. 일정의 보이는 항목을 빠짐없이 한 번씩 보내야 합니다 */
    private static List<PlanItemResult> inOrder(List<PlanItemResult> items, List<String> itemIds) {
        Map<String, PlanItemResult> byId = items.stream()
                .collect(Collectors.toMap(item -> String.valueOf(item.id()), Function.identity()));
        Set<String> seen = new HashSet<>();
        List<PlanItemResult> ordered = new ArrayList<>(itemIds.size());
        for (String id : itemIds) {
            PlanItemResult item = byId.get(id == null ? "" : id.strip());
            if (item == null || !seen.add(id.strip())) {
                throw new BusinessException(PlanErrorCode.PLAN_ITEM_NOT_FOUND);
            }
            ordered.add(item);
        }
        if (ordered.size() != items.size()) {
            throw new BusinessException(PlanErrorCode.PLAN_ITEM_NOT_FOUND);
        }
        return ordered;
    }

    private static List<GeoPoint> points(List<PlanItemResult> items) {
        return items.stream().map(item -> new GeoPoint(item.place().latitude(), item.place().longitude())).toList();
    }
}
