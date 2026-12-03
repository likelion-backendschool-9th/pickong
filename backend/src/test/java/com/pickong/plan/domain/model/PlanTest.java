package com.pickong.plan.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.pickong.common.error.BusinessException;
import com.pickong.plan.domain.PlanErrorCode;
import com.pickong.plan.domain.vo.PlanItemDraft;
import com.pickong.plan.domain.vo.PlanStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PlanTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-03T10:00:00Z");
    private static final OffsetDateTime LATER = NOW.plusHours(1);
    private static final LocalDate DATE = LocalDate.parse("2026-12-12");

    @Nested
    @DisplayName("만들기")
    class Create {

        @Test
        @DisplayName("계획 중으로 만들고, 앞뒤 공백을 지우고, 장소는 0부터 순서를 매김")
        void create() {
            Plan plan = Plan.create(7L, "  성수 나들이 ", DATE, " 성수동 ", "  ",
                    List.of(draft(null, 10L, "12:00"), draft(null, 11L, null)), NOW);

            assertThat(plan.getId()).isNull();
            assertThat(plan.getPublicId()).isNotNull();
            assertThat(plan.getUserId()).isEqualTo(7L);
            assertThat(plan.getTitle()).isEqualTo("성수 나들이");
            assertThat(plan.getRegion()).isEqualTo("성수동");
            assertThat(plan.getMemo()).isNull();
            assertThat(plan.getStatus()).isEqualTo(PlanStatus.PLANNING);
            assertThat(plan.getItems())
                    .extracting(PlanItem::getPlaceId, PlanItem::getSortOrder, PlanItem::getFixedTime, PlanItem::isVisited)
                    .containsExactly(tuple(10L, 0, LocalTime.NOON, false), tuple(11L, 1, null, false));
        }

        @Test
        @DisplayName("제목이 없거나 40자를 넘으면 거절")
        void title() {
            assertCode(() -> Plan.create(7L, " ", DATE, null, null, List.of(), NOW), PlanErrorCode.PLAN_TITLE_REQUIRED);
            assertCode(() -> Plan.create(7L, null, DATE, null, null, List.of(), NOW), PlanErrorCode.PLAN_TITLE_REQUIRED);
            assertCode(() -> Plan.create(7L, "가".repeat(41), DATE, null, null, List.of(), NOW), PlanErrorCode.PLAN_TITLE_TOO_LONG);
            assertThat(Plan.create(7L, "가".repeat(40), DATE, null, null, List.of(), NOW).getTitle()).hasSize(40);
        }

        @Test
        @DisplayName("날짜 없음 · 지역 30자 · 메모 100자 초과는 거절")
        void otherFields() {
            assertCode(() -> Plan.create(7L, "a", null, null, null, List.of(), NOW), PlanErrorCode.INVALID_PLAN_DATE);
            assertCode(() -> Plan.create(7L, "a", DATE, "가".repeat(31), null, List.of(), NOW), PlanErrorCode.PLAN_REGION_TOO_LONG);
            assertCode(() -> Plan.create(7L, "a", DATE, null, "가".repeat(101), List.of(), NOW), PlanErrorCode.PLAN_MEMO_TOO_LONG);
        }

        @Test
        @DisplayName("같은 장소 두 번 · 30곳 초과는 거절")
        void items() {
            assertCode(() -> Plan.create(7L, "a", DATE, null, null, List.of(draft(null, 1L, null), draft(null, 1L, null)), NOW),
                    PlanErrorCode.DUPLICATE_PLAN_PLACE);
            List<PlanItemDraft> many = IntStream.rangeClosed(1, 31).mapToObj(i -> draft(null, i, null)).toList();
            assertCode(() -> Plan.create(7L, "a", DATE, null, null, many, NOW), PlanErrorCode.TOO_MANY_PLAN_ITEMS);
        }
    }

    @Nested
    @DisplayName("장소 목록 저장")
    class ReplaceItems {

        @Test
        @DisplayName("같은 id · 같은 장소는 그대로 두고 순서 · 고정 시간만 바꿈, 빠진 항목은 없어지고 새 항목은 id 없이 추가")
        void replace() {
            Plan plan = saved(PlanStatus.PLANNING, item(1L, 10L, false), item(2L, 11L, false), item(3L, 12L, false));

            plan.replaceItems(List.of(draft(3L, 12L, "18:00"), draft(1L, 10L, null), draft(null, 13L, null)), LATER);

            assertThat(plan.getItems())
                    .extracting(PlanItem::getId, PlanItem::getPlaceId, PlanItem::getSortOrder, PlanItem::getFixedTime)
                    .containsExactly(
                            tuple(3L, 12L, 0, LocalTime.of(18, 0)),
                            tuple(1L, 10L, 1, null),
                            tuple(null, 13L, 2, null));
            assertThat(plan.getUpdatedAt()).isEqualTo(LATER);
        }

        @Test
        @DisplayName("id가 같아도 장소가 바뀌면 새 항목 (방문 여부를 다른 장소로 옮기지 않음)")
        void idWithOtherPlace() {
            Plan plan = saved(PlanStatus.UPCOMING, item(1L, 10L, true));

            plan.replaceItems(List.of(draft(1L, 99L, null)), LATER);

            assertThat(plan.getItems()).extracting(PlanItem::getId, PlanItem::getPlaceId, PlanItem::isVisited)
                    .containsExactly(tuple(null, 99L, false));
        }

        @Test
        @DisplayName("다녀온 일정은 409 PLAN_DONE")
        void done() {
            Plan plan = saved(PlanStatus.DONE, item(1L, 10L, true));
            assertCode(() -> plan.replaceItems(List.of(), LATER), PlanErrorCode.PLAN_DONE);
        }
    }

    @Nested
    @DisplayName("상태")
    class Status {

        @Test
        @DisplayName("계획 완료 ⇄ 다시 수정")
        void toggle() {
            Plan plan = saved(PlanStatus.PLANNING, item(1L, 10L, false));
            plan.changeStatus(PlanStatus.UPCOMING, LATER);
            assertThat(plan.getStatus()).isEqualTo(PlanStatus.UPCOMING);
            plan.changeStatus(PlanStatus.PLANNING, LATER);
            assertThat(plan.getStatus()).isEqualTo(PlanStatus.PLANNING);
        }

        @Test
        @DisplayName("장소 없이 계획 완료는 EMPTY_PLAN, 다시 수정은 됨")
        void empty() {
            Plan plan = saved(PlanStatus.UPCOMING);
            plan.changeStatus(PlanStatus.PLANNING, LATER);
            assertCode(() -> plan.changeStatus(PlanStatus.UPCOMING, LATER), PlanErrorCode.EMPTY_PLAN);
        }

        @Test
        @DisplayName("DONE으로는 바꿀 수 없고, 다녀온 일정은 상태를 바꿀 수 없음")
        void done() {
            assertCode(() -> saved(PlanStatus.PLANNING, item(1L, 10L, false)).changeStatus(PlanStatus.DONE, LATER),
                    PlanErrorCode.INVALID_PLAN_STATUS);
            assertCode(() -> saved(PlanStatus.DONE, item(1L, 10L, true)).changeStatus(PlanStatus.PLANNING, LATER),
                    PlanErrorCode.PLAN_DONE);
        }
    }

    @Nested
    @DisplayName("방문 기록")
    class RecordVisits {

        @Test
        @DisplayName("체크한 곳은 다녀온 곳, 안 한 곳은 '안 간 곳'으로 남고, 추가한 곳은 끝에 다녀온 곳으로 붙음. 일정은 다녀옴")
        void first() {
            Plan plan = saved(PlanStatus.UPCOMING, item(1L, 10L, false), item(2L, 11L, false));

            List<Long> newly = plan.recordVisits(List.of(1L), List.of(), List.of(20L), LATER);

            assertThat(plan.getStatus()).isEqualTo(PlanStatus.DONE);
            assertThat(plan.getItems())
                    .extracting(PlanItem::getId, PlanItem::getPlaceId, PlanItem::getSortOrder, PlanItem::isVisited,
                            PlanItem::getVisitedAt, PlanItem::isExtra)
                    .containsExactly(
                            tuple(1L, 10L, 0, true, LATER, false),
                            tuple(2L, 11L, 1, false, null, false),
                            tuple(null, 20L, 2, true, LATER, true));
            assertThat(newly).containsExactly(10L, 20L);
        }

        @Test
        @DisplayName("다녀온 일정 고치기: 안 간 곳 빼기 · 체크 풀기 · 들른 곳 추가. 이미 다녀온 곳은 다시 '처음 방문'으로 세지 않음")
        void fixDone() {
            Plan plan = saved(PlanStatus.DONE, item(1L, 10L, true), item(2L, 11L, false), item(3L, 12L, true));

            List<Long> newly = plan.recordVisits(List.of(1L), List.of(2L), List.of(30L), LATER);

            assertThat(plan.getStatus()).isEqualTo(PlanStatus.DONE);
            assertThat(plan.getItems())
                    .extracting(PlanItem::getId, PlanItem::getSortOrder, PlanItem::isVisited, PlanItem::getVisitedAt)
                    .containsExactly(
                            tuple(1L, 0, true, NOW),
                            tuple(3L, 1, false, null),
                            tuple(null, 2, true, LATER));
            assertThat(newly).containsExactly(30L);
        }

        @Test
        @DisplayName("이미 일정에 있는 장소를 추가하면 그 항목을 다녀온 곳으로 표시 (중복으로 넣지 않음)")
        void extraAlreadyInPlan() {
            Plan plan = saved(PlanStatus.UPCOMING, item(1L, 10L, false));

            List<Long> newly = plan.recordVisits(List.of(), List.of(), List.of(10L, 10L), LATER);

            assertThat(plan.getItems()).extracting(PlanItem::getId, PlanItem::isVisited).containsExactly(tuple(1L, true));
            assertThat(newly).containsExactly(10L);
        }

        @Test
        @DisplayName("뺀 장소를 같은 요청에서 다시 추가하면 새 항목으로 끝에 붙음")
        void removeAndAddSamePlace() {
            Plan plan = saved(PlanStatus.DONE, item(1L, 10L, false), item(2L, 11L, true));

            plan.recordVisits(List.of(2L), List.of(1L), List.of(10L), LATER);

            assertThat(plan.getItems()).extracting(PlanItem::getId, PlanItem::getPlaceId, PlanItem::isExtra)
                    .containsExactly(tuple(2L, 11L, false), tuple(null, 10L, true));
        }

        @Test
        @DisplayName("이 일정에 없는 항목 id는 PLAN_ITEM_NOT_FOUND")
        void unknownItem() {
            Plan plan = saved(PlanStatus.UPCOMING, item(1L, 10L, false));
            assertCode(() -> plan.recordVisits(List.of(99L), List.of(), List.of(), LATER), PlanErrorCode.PLAN_ITEM_NOT_FOUND);
            assertCode(() -> plan.recordVisits(List.of(), List.of(99L), List.of(), LATER), PlanErrorCode.PLAN_ITEM_NOT_FOUND);
        }

        @Test
        @DisplayName("모두 빼서 남는 장소가 없으면 EMPTY_PLAN")
        void empty() {
            Plan plan = saved(PlanStatus.DONE, item(1L, 10L, true));
            assertCode(() -> plan.recordVisits(List.of(), List.of(1L), List.of(), LATER), PlanErrorCode.EMPTY_PLAN);
        }

        @ParameterizedTest
        @EnumSource(PlanStatus.class)
        @DisplayName("어느 상태에서든 기록할 수 있고 끝나면 다녀옴")
        void anyStatus(PlanStatus status) {
            Plan plan = saved(status, item(1L, 10L, false));
            plan.recordVisits(List.of(1L), List.of(), List.of(), LATER);
            assertThat(plan.getStatus()).isEqualTo(PlanStatus.DONE);
        }
    }

    private static Plan saved(PlanStatus status, PlanItem... items) {
        return Plan.builder()
                .id(1L)
                .publicId(UUID.randomUUID())
                .userId(7L)
                .title("일정")
                .planDate(DATE)
                .status(status)
                .createdAt(NOW)
                .updatedAt(NOW)
                .items(new ArrayList<>(List.of(items)))
                .build();
    }

    private static PlanItem item(long id, long placeId, boolean visited) {
        return PlanItem.builder().id(id).placeId(placeId).visited(visited).visitedAt(visited ? NOW : null).build();
    }

    private static PlanItemDraft draft(Long itemId, long placeId, String fixedTime) {
        return new PlanItemDraft(itemId, placeId, fixedTime == null ? null : LocalTime.parse(fixedTime));
    }

    private static void assertCode(Runnable action, PlanErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }
}
