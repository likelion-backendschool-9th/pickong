package com.pickong.plan.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.place.application.port.in.PlaceLinkUseCase;
import com.pickong.plan.application.port.out.PlanPersistencePort;
import com.pickong.plan.application.port.out.PlanQueryPort;
import com.pickong.plan.application.port.out.PlanRouteLegPort;
import com.pickong.plan.application.port.out.PlanRouteUsagePort;
import com.pickong.plan.domain.model.Plan;
import com.pickong.plan.domain.model.PlanItem;
import com.pickong.plan.domain.vo.PlanStatus;
import com.pickong.route.application.port.in.TravelTimeQueryUseCase;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/** 장소 삭제(#508) 때 일정에서 그 장소 빼기. 실제 SQL(plan_items 삭제 · 순서)은 MyPlaceDeleteIntegrationTest */
class PlanRemovePlaceTest {

    private static final long PLACE = 20L;

    private final PlanPersistencePort persistence = mock(PlanPersistencePort.class);
    private final PlanCommandService service = new PlanCommandService(persistence, mock(PlanQueryPort.class),
            mock(PlaceLinkUseCase.class), mock(SavedPlaceCommandUseCase.class), mock(PlanRouteUsagePort.class),
            mock(PlanRouteLegPort.class), mock(TravelTimeQueryUseCase.class), mock(PlanRouteProperties.class),
            mock(ApplicationEventPublisher.class), Clock.systemUTC());

    @Test
    @DisplayName("그 장소가 들어 있는 일정마다 잠가 읽고, 그 항목을 빼고 남은 순서를 0부터 다시 매겨 반영한다. 다녀온 일정도 같다")
    void dropsPlaceFromEveryPlan() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        given(persistence.findPlanIdsWithPlace(PLACE)).willReturn(List.of(first, second));
        given(persistence.findForUpdate(first)).willReturn(Optional.of(plan(first, PlanStatus.PLANNING, 10L, PLACE, 30L)));
        given(persistence.findForUpdate(second)).willReturn(Optional.of(plan(second, PlanStatus.DONE, PLACE)));

        service.removePlace(PLACE);

        ArgumentCaptor<Plan> saved = ArgumentCaptor.forClass(Plan.class);
        verify(persistence, org.mockito.Mockito.times(2)).update(saved.capture());
        Plan planning = saved.getAllValues().get(0);
        assertThat(planning.getItems()).extracting(PlanItem::getPlaceId).containsExactly(10L, 30L);
        assertThat(planning.getItems()).extracting(PlanItem::getSortOrder).containsExactly(0, 1);
        assertThat(saved.getAllValues().get(1).getItems()).isEmpty();
    }

    @Test
    @DisplayName("그 장소가 든 일정이 없으면 아무것도 바꾸지 않는다")
    void nothingToRemove() {
        given(persistence.findPlanIdsWithPlace(PLACE)).willReturn(List.of());

        service.removePlace(PLACE);

        verify(persistence, never()).update(org.mockito.ArgumentMatchers.any());
    }

    private static Plan plan(UUID publicId, PlanStatus status, long... placeIds) {
        List<PlanItem> items = new ArrayList<>();
        for (int i = 0; i < placeIds.length; i++) {
            items.add(PlanItem.builder().id(100L + i).placeId(placeIds[i]).sortOrder(i).build());
        }
        return Plan.builder().id(1L).publicId(publicId).userId(7L).title("성수 나들이").status(status).items(items).build();
    }
}
