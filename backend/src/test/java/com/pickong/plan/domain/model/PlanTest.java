package com.pickong.plan.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.pickong.common.error.BusinessException;
import com.pickong.plan.domain.PlanErrorCode;
import com.pickong.plan.domain.vo.PlanItemDraft;
import com.pickong.plan.domain.vo.PlanStatus;
import com.pickong.plan.domain.vo.VisitDraft;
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
    @DisplayName("날짜 바꾸기 (#495)")
    class ChangeDate {

        @ParameterizedTest
        @EnumSource(value = PlanStatus.class, names = {"PLANNING", "UPCOMING"})
        @DisplayName("다른 날짜면 바꾸고 바꾼 시각을 남김. 상태는 그대로")
        void change(PlanStatus status) {
            Plan plan = saved(status, item(1L, 10L, false));
            assertThat(plan.changeDate(DATE.plusDays(7), LATER)).isTrue();
            assertThat(plan.getPlanDate()).isEqualTo(DATE.plusDays(7));
            assertThat(plan.getDateChangedAt()).isEqualTo(LATER);
            assertThat(plan.getUpdatedAt()).isEqualTo(LATER);
            assertThat(plan.getStatus()).isEqualTo(status);
        }

        @Test
        @DisplayName("같은 날짜면 아무것도 바꾸지 않음 (알림을 다시 보내지 않도록)")
        void sameDate() {
            Plan plan = saved(PlanStatus.UPCOMING, item(1L, 10L, false));
            assertThat(plan.changeDate(DATE, LATER)).isFalse();
            assertThat(plan.getDateChangedAt()).isNull();
            assertThat(plan.getUpdatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("날짜 없음은 INVALID_PLAN_DATE, 다녀온 일정은 PLAN_DONE")
        void rejected() {
            assertCode(() -> saved(PlanStatus.PLANNING).changeDate(null, LATER), PlanErrorCode.INVALID_PLAN_DATE);
            assertCode(() -> saved(PlanStatus.DONE, item(1L, 10L, true)).changeDate(DATE.plusDays(1), LATER),
                    PlanErrorCode.PLAN_DONE);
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
        @DisplayName("다녀온 곳 · 안 간 곳을 표시하고, 새로 추가한 곳은 다녀온 곳으로 넣음. 일정은 다녀옴")
        void first() {
            Plan plan = saved(PlanStatus.UPCOMING, item(1L, 10L, false), item(2L, 11L, false));

            List<Long> newly = plan.recordVisits(List.of(visit(1L, 10L, true), visit(2L, 11L, false), visit(null, 20L, false)), LATER);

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
        @DisplayName("다녀온 일정 고치기: 목록에 없는 곳은 빠지고, 보낸 순서대로 옮기고, 체크를 풀 수 있음. 이미 다녀온 곳은 다시 세지 않음")
        void fixDone() {
            Plan plan = saved(PlanStatus.DONE, item(1L, 10L, true), item(2L, 11L, false), item(3L, 12L, true));

            List<Long> newly = plan.recordVisits(List.of(visit(null, 30L, true), visit(3L, 12L, false), visit(1L, 10L, true)), LATER);

            assertThat(plan.getStatus()).isEqualTo(PlanStatus.DONE);
            assertThat(plan.getItems())
                    .extracting(PlanItem::getId, PlanItem::getPlaceId, PlanItem::getSortOrder, PlanItem::isVisited, PlanItem::getVisitedAt)
                    .containsExactly(
                            tuple(null, 30L, 0, true, LATER),
                            tuple(3L, 12L, 1, false, null),
                            tuple(1L, 10L, 2, true, NOW));
            assertThat(newly).containsExactly(30L);
        }

        @Test
        @DisplayName("뺀 장소를 같은 요청에서 새로 추가하면 새 항목")
        void removeAndAddSamePlace() {
            Plan plan = saved(PlanStatus.DONE, item(1L, 10L, false), item(2L, 11L, true));

            plan.recordVisits(List.of(visit(2L, 11L, true), visit(null, 10L, true)), LATER);

            assertThat(plan.getItems()).extracting(PlanItem::getId, PlanItem::getPlaceId, PlanItem::isExtra)
                    .containsExactly(tuple(2L, 11L, false), tuple(null, 10L, true));
        }

        @Test
        @DisplayName("이 일정에 없는 항목 id · 장소가 맞지 않는 id · 같은 id 두 번은 PLAN_ITEM_NOT_FOUND")
        void unknownItem() {
            assertCode(() -> saved(PlanStatus.UPCOMING, item(1L, 10L, false)).recordVisits(List.of(visit(99L, 10L, true)), LATER),
                    PlanErrorCode.PLAN_ITEM_NOT_FOUND);
            assertCode(() -> saved(PlanStatus.UPCOMING, item(1L, 10L, false)).recordVisits(List.of(visit(1L, 11L, true)), LATER),
                    PlanErrorCode.PLAN_ITEM_NOT_FOUND);
            assertCode(() -> saved(PlanStatus.UPCOMING, item(1L, 10L, false), item(2L, 11L, false))
                    .recordVisits(List.of(visit(1L, 10L, true), visit(1L, 11L, true)), LATER), PlanErrorCode.PLAN_ITEM_NOT_FOUND);
        }

        @Test
        @DisplayName("같은 장소 두 번은 DUPLICATE_PLAN_PLACE, 빈 목록은 EMPTY_PLAN, 30곳 초과는 TOO_MANY_PLAN_ITEMS")
        void invalidList() {
            assertCode(() -> saved(PlanStatus.DONE, item(1L, 10L, true)).recordVisits(List.of(visit(1L, 10L, true), visit(null, 10L, true)), LATER),
                    PlanErrorCode.DUPLICATE_PLAN_PLACE);
            assertCode(() -> saved(PlanStatus.DONE, item(1L, 10L, true)).recordVisits(List.of(), LATER), PlanErrorCode.EMPTY_PLAN);
            List<VisitDraft> many = IntStream.rangeClosed(1, 31).mapToObj(i -> visit(null, i, true)).toList();
            assertCode(() -> saved(PlanStatus.DONE).recordVisits(many, LATER), PlanErrorCode.TOO_MANY_PLAN_ITEMS);
        }

        @ParameterizedTest
        @EnumSource(PlanStatus.class)
        @DisplayName("어느 상태에서든 기록할 수 있고 끝나면 다녀옴")
        void anyStatus(PlanStatus status) {
            Plan plan = saved(status, item(1L, 10L, false));
            plan.recordVisits(List.of(visit(1L, 10L, true)), LATER);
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

    private static VisitDraft visit(Long itemId, long placeId, boolean visited) {
        return new VisitDraft(itemId, placeId, visited);
    }

    private static PlanItemDraft draft(Long itemId, long placeId, String fixedTime) {
        return new PlanItemDraft(itemId, placeId, fixedTime == null ? null : LocalTime.parse(fixedTime));
    }

    private static void assertCode(Runnable action, PlanErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }
}
