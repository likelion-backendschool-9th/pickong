package com.pickong.plan.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.plan.domain.vo.TravelTimeTable;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VisitOrderOptimizerTest {

    @Test
    @DisplayName("1번 장소에서 출발해 이동 시간 합이 가장 짧은 순서")
    void shortest() {
        List<Integer> order = optimize(line(0, 30, 10, 20), times(null, null, null, null));

        assertThat(order).containsExactly(0, 2, 3, 1);
    }

    @Test
    @DisplayName("1번 장소는 옮기지 않는다 (다른 곳에서 출발하는 게 더 짧아도)")
    void keepsStart() {
        // 20에서 출발: 20 → 30 → 10 → 0 = 40분. 0에서 출발하면 30분이지만 1번(20)을 옮기지 않음
        List<Integer> order = optimize(line(20, 0, 10, 30), times(null, null, null, null));

        assertThat(order).containsExactly(0, 3, 2, 1);
    }

    @Test
    @DisplayName("고정 시간이 있는 장소끼리는 시간 순서를 지키고, 나머지만 옮긴다")
    void keepsFixedTimeOrder() {
        // 자유롭게면 0 → 10 → 20 → 30. 30(11:00)이 20(12:00)보다 먼저여야 해서 0 → 10 → 30 → 20
        List<Integer> order = optimize(line(0, 30, 10, 20), times(null, "11:00", null, "12:00"));

        assertThat(order).containsExactly(0, 2, 1, 3);
    }

    @Test
    @DisplayName("고정 시간이 같으면 지금 순서를 지킨다")
    void sameFixedTimeKeepsCurrentOrder() {
        List<Integer> order = optimize(line(0, 20, 10), times(null, "12:00", "12:00"));

        assertThat(order).containsExactly(0, 1, 2);
    }

    @Test
    @DisplayName("장소가 2곳 이하면 그대로")
    void tooFew() {
        assertThat(optimize(line(0), times((String) null))).containsExactly(0);
        assertThat(optimize(line(10, 0), times(null, null))).containsExactly(0, 1);
    }

    @Test
    @DisplayName("완전 탐색: 무작위 표에서 가능한 모든 순서를 따진 값과 같다")
    void exactMatchesBruteForce() {
        Random random = new Random(395);
        for (int round = 0; round < 200; round++) {
            int n = 3 + random.nextInt(5);
            TravelTimeTable table = randomTable(random, n);
            List<LocalTime> fixed = randomFixedTimes(random, n);

            List<Integer> order = VisitOrderOptimizer.optimize(fixed, table);

            assertThat(order.get(0)).isZero();
            assertThat(respectsFixedOrder(order, fixed)).isTrue();
            assertThat(table.total(order)).as("round %d", round).isEqualTo(bruteForce(table, fixed));
        }
    }

    @Test
    @DisplayName("근사(옮길 곳이 12곳 초과): 한 줄로 놓인 장소는 가까운 순서대로 찾는다")
    void approximateOnLine() {
        List<Integer> positions = new ArrayList<>();
        for (int x = 1; x < 20; x++) {
            positions.add(x * 10);
        }
        Collections.shuffle(positions, new Random(7));
        positions.add(0, 0);

        List<Integer> order = optimize(line(positions.stream().mapToInt(Integer::intValue).toArray()), times(new String[20]));

        assertThat(order.stream().map(positions::get).toList()).isSorted();
    }

    @Test
    @DisplayName("근사: 고정 시간 순서를 지키고 모든 장소를 한 번씩 들른다")
    void approximateKeepsFixedOrder() {
        Random random = new Random(11);
        for (int round = 0; round < 20; round++) {
            int n = 14 + random.nextInt(17);
            TravelTimeTable table = randomTable(random, n);
            List<LocalTime> fixed = randomFixedTimes(random, n);

            List<Integer> order = VisitOrderOptimizer.optimize(fixed, table);

            assertThat(order.get(0)).isZero();
            assertThat(order).containsExactlyInAnyOrderElementsOf(range(n));
            assertThat(respectsFixedOrder(order, fixed)).isTrue();
        }
    }

    @Test
    @DisplayName("1번 장소의 고정 시간은 따지지 않는다 (1번은 옮기지 않으므로)")
    void ignoresStartFixedTime() {
        List<Integer> order = optimize(line(0, 20, 10), times("15:00", "10:00", null));

        assertThat(order).containsExactly(0, 2, 1);
    }

    @Test
    @DisplayName("완전 탐색과 근사의 경계: 옮길 곳 12곳(완전 탐색) · 13곳(근사) 모두 한 줄 위 순서를 찾는다")
    void exactAndApproximateBoundary() {
        for (int movable : new int[] {VisitOrderOptimizer.EXACT_LIMIT, VisitOrderOptimizer.EXACT_LIMIT + 1}) {
            List<Integer> positions = new ArrayList<>();
            for (int x = 1; x <= movable; x++) {
                positions.add(x * 10);
            }
            Collections.shuffle(positions, new Random(movable));
            positions.add(0, 0);
            String[] noTimes = new String[movable + 1];

            List<Integer> order = optimize(line(positions.stream().mapToInt(Integer::intValue).toArray()), times(noTimes));

            assertThat(order.stream().map(positions::get).toList()).as("옮길 곳 %d곳", movable).isSorted();
        }
    }

    @Test
    @DisplayName("respectsFixedTimes: 추천과 같은 기준으로 고정 시간 순서를 지키는지 (1번 장소 제외)")
    void respectsFixedTimes() {
        List<LocalTime> fixed = times(null, "12:00", "11:00");

        assertThat(VisitOrderOptimizer.respectsFixedTimes(fixed, List.of(0, 1, 2))).isFalse();
        assertThat(VisitOrderOptimizer.respectsFixedTimes(fixed, List.of(0, 2, 1))).isTrue();
        assertThat(VisitOrderOptimizer.respectsFixedTimes(times("15:00", "10:00", null), List.of(0, 1, 2))).isTrue();
    }

    @Test
    @DisplayName("장소 수와 표 크기가 다르면 IllegalArgumentException")
    void sizeMismatch() {
        assertThatThrownBy(() -> VisitOrderOptimizer.optimize(times(null, null), line(0, 1, 2)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── helpers ──────────────────────────────

    private static List<Integer> optimize(TravelTimeTable table, List<LocalTime> fixedTimes) {
        return VisitOrderOptimizer.optimize(fixedTimes, table);
    }

    /** 한 줄 위의 위치: 이동 시간 = 위치 차이 */
    private static TravelTimeTable line(int... positions) {
        List<List<Integer>> rows = new ArrayList<>();
        for (int a : positions) {
            List<Integer> row = new ArrayList<>();
            for (int b : positions) {
                row.add(Math.abs(a - b));
            }
            rows.add(row);
        }
        return TravelTimeTable.of(rows, true);
    }

    private static List<LocalTime> times(String... values) {
        return Arrays.stream(values).map(v -> v == null ? null : LocalTime.parse(v)).toList();
    }

    private static TravelTimeTable randomTable(Random random, int n) {
        List<List<Integer>> rows = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            List<Integer> row = new ArrayList<>();
            for (int j = 0; j < n; j++) {
                row.add(i == j ? 0 : 1 + random.nextInt(60));
            }
            rows.add(row);
        }
        return TravelTimeTable.of(rows, true);
    }

    private static List<LocalTime> randomFixedTimes(Random random, int n) {
        List<LocalTime> fixed = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            fixed.add(random.nextInt(3) == 0 ? LocalTime.of(10 + random.nextInt(4), 0) : null);
        }
        return fixed;
    }

    private static boolean respectsFixedOrder(List<Integer> order, List<LocalTime> fixed) {
        for (int a = 1; a < order.size(); a++) {
            for (int b = a + 1; b < order.size(); b++) {
                LocalTime ta = fixed.get(order.get(a));
                LocalTime tb = fixed.get(order.get(b));
                if (ta != null && tb != null && (ta.isAfter(tb) || (ta.equals(tb) && order.get(a) > order.get(b)))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int bruteForce(TravelTimeTable table, List<LocalTime> fixed) {
        int[] best = {Integer.MAX_VALUE};
        permute(new ArrayList<>(range(table.size()).subList(1, table.size())), 0, rest -> {
            List<Integer> order = new ArrayList<>();
            order.add(0);
            order.addAll(rest);
            if (respectsFixedOrder(order, fixed)) {
                best[0] = Math.min(best[0], table.total(order));
            }
        });
        return best[0];
    }

    private static void permute(List<Integer> items, int k, java.util.function.Consumer<List<Integer>> visit) {
        if (k == items.size()) {
            visit.accept(items);
            return;
        }
        for (int i = k; i < items.size(); i++) {
            Collections.swap(items, k, i);
            permute(items, k + 1, visit);
            Collections.swap(items, k, i);
        }
    }

    private static List<Integer> range(int n) {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(i);
        }
        return list;
    }
}
