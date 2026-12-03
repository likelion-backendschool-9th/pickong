package com.pickong.plan.domain.policy;

import com.pickong.plan.domain.vo.TravelTimeTable;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 동선 추천: 이동 시간 합이 가장 짧은 방문 순서를 찾습니다(#395, backend_blueprint 5.1.4).
 * <ul>
 *   <li><b>출발:</b> 지금 1번 장소(0번 자리)에서 출발하고, 그 장소는 옮기지 않습니다.</li>
 *   <li><b>고정 시간:</b> 시간이 정해진 장소끼리는 시간 순서를 지킵니다(같은 시간이면 지금 순서). 나머지 장소는 어디로든 옮깁니다.
 *       1번 장소는 옮기지 않으므로 1번의 시간은 따지지 않습니다.</li>
 *   <li>돌아오는 길은 세지 않습니다(마지막 장소에서 끝).</li>
 * </ul>
 * 옮길 장소가 {@value #EXACT_LIMIT}곳 이하면 모든 경우를 따져(비트마스크 DP) 항상 가장 짧은 순서를 찾고,
 * 그보다 많으면 가까운 곳부터 고른 뒤 구간 뒤집기 · 한 곳 옮기기로 줄여 가는 근사입니다.
 * 외부 API · DB를 모르는 순수 계산입니다.
 */
public final class VisitOrderOptimizer {

    /** 완전 탐색할 수 있는 옮길 장소 수(1번 제외). 2^12 × 12 × 12 ≈ 59만 번 계산 */
    static final int EXACT_LIMIT = 12;

    private static final int INF = Integer.MAX_VALUE / 2;
    private static final int MAX_IMPROVE_PASSES = 100;

    private VisitOrderOptimizer() {
    }

    /**
     * @param fixedTimes 지금 순서대로 각 장소의 고정 시간(없으면 null). 크기가 표와 같아야 합니다
     * @return 추천 순서(지금 목록의 자리 번호). 항상 0으로 시작합니다
     */
    public static List<Integer> optimize(List<LocalTime> fixedTimes, TravelTimeTable table) {
        int n = fixedTimes.size();
        if (table.size() != n) {
            throw new IllegalArgumentException("장소 수(" + n + ")와 이동 시간 표 크기(" + table.size() + ")가 다릅니다");
        }
        if (n <= 2) {
            return identity(n);
        }
        int[] mustFollow = mustFollow(fixedTimes);
        return n - 1 <= EXACT_LIMIT ? exact(table, mustFollow) : approximate(table, mustFollow);
    }

    /**
     * 이 순서가 고정 시간 순서를 지키는지(1번 장소 제외, 같은 시간이면 지금 순서). 추천과 같은 기준입니다.
     *
     * @param order 지금 목록의 자리 번호를 방문 순서대로 놓은 것. 0으로 시작해야 합니다
     */
    public static boolean respectsFixedTimes(List<LocalTime> fixedTimes, List<Integer> order) {
        return fixedTimes.size() <= 2 || respectsFixedOrder(order, mustFollow(fixedTimes));
    }

    /**
     * 장소 k(1..n-1)보다 먼저 가야 하는 장소들의 비트(자리 j는 j-1번 비트).
     * 고정 시간이 더 이르거나, 같으면 지금 순서가 앞인 고정 장소입니다.
     */
    private static int[] mustFollow(List<LocalTime> fixedTimes) {
        int n = fixedTimes.size();
        int[] before = new int[n];
        for (int k = 1; k < n; k++) {
            LocalTime tk = fixedTimes.get(k);
            if (tk == null) {
                continue;
            }
            for (int j = 1; j < n; j++) {
                LocalTime tj = fixedTimes.get(j);
                if (j != k && tj != null && (tj.isBefore(tk) || (tj.equals(tk) && j < k))) {
                    before[k] |= 1 << (j - 1);
                }
            }
        }
        return before;
    }

    /** dp[mask][v]: 0에서 출발해 mask의 장소를 모두 들르고 v에서 끝나는 가장 짧은 시간 */
    private static List<Integer> exact(TravelTimeTable table, int[] before) {
        int n = table.size();
        int m = n - 1;
        int full = (1 << m) - 1;
        int[][] dp = new int[1 << m][m];
        int[][] parent = new int[1 << m][m];
        for (int[] row : dp) {
            Arrays.fill(row, INF);
        }
        for (int v = 0; v < m; v++) {
            if (before[v + 1] == 0) {
                dp[1 << v][v] = table.minutes(0, v + 1);
                parent[1 << v][v] = -1;
            }
        }
        for (int mask = 1; mask <= full; mask++) {
            for (int v = 0; v < m; v++) {
                int cost = dp[mask][v];
                if (cost >= INF) {
                    continue;
                }
                for (int w = 0; w < m; w++) {
                    int bit = 1 << w;
                    if ((mask & bit) != 0 || (before[w + 1] & ~mask) != 0) {
                        continue;
                    }
                    int next = cost + table.minutes(v + 1, w + 1);
                    if (next < dp[mask | bit][w]) {
                        dp[mask | bit][w] = next;
                        parent[mask | bit][w] = v;
                    }
                }
            }
        }
        int last = 0;
        for (int v = 1; v < m; v++) {
            if (dp[full][v] < dp[full][last]) {
                last = v;
            }
        }
        List<Integer> order = new ArrayList<>(n);
        int mask = full;
        for (int v = last; v != -1; ) {
            order.add(v + 1);
            int previous = parent[mask][v];
            mask &= ~(1 << v);
            v = previous;
        }
        order.add(0);
        Collections.reverse(order);
        return order;
    }

    private static List<Integer> approximate(TravelTimeTable table, int[] before) {
        List<Integer> order = nearestNeighbor(table, before);
        for (int pass = 0; pass < MAX_IMPROVE_PASSES && improve(order, table, before); pass++) {
            // 더 줄일 수 없을 때까지 반복
        }
        return order;
    }

    /** 0에서 출발해, 지금 갈 수 있는(먼저 가야 할 곳을 모두 들른) 장소 중 가장 가까운 곳을 차례로 고릅니다 */
    private static List<Integer> nearestNeighbor(TravelTimeTable table, int[] before) {
        int n = table.size();
        List<Integer> order = new ArrayList<>(n);
        order.add(0);
        int visited = 0;
        int current = 0;
        for (int step = 1; step < n; step++) {
            int best = -1;
            for (int w = 1; w < n; w++) {
                int bit = 1 << (w - 1);
                if ((visited & bit) != 0 || (before[w] & ~visited) != 0) {
                    continue;
                }
                if (best == -1 || table.minutes(current, w) < table.minutes(current, best)) {
                    best = w;
                }
            }
            order.add(best);
            visited |= 1 << (best - 1);
            current = best;
        }
        return order;
    }

    /** 구간 뒤집기(2-opt)와 한 곳 옮기기 중 이동 시간이 줄어드는 첫 변경을 적용합니다. 바꿨으면 true */
    private static boolean improve(List<Integer> order, TravelTimeTable table, int[] before) {
        int n = order.size();
        int current = table.total(order);
        for (int i = 1; i < n - 1; i++) {
            for (int j = i + 1; j < n; j++) {
                List<Integer> reversed = new ArrayList<>(order);
                Collections.reverse(reversed.subList(i, j + 1));
                if (accept(order, reversed, current, table, before)) {
                    return true;
                }
            }
        }
        for (int from = 1; from < n; from++) {
            for (int to = 1; to < n; to++) {
                if (from == to) {
                    continue;
                }
                List<Integer> moved = new ArrayList<>(order);
                moved.add(to, moved.remove(from));
                if (accept(order, moved, current, table, before)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean accept(List<Integer> order, List<Integer> candidate, int current, TravelTimeTable table, int[] before) {
        if (table.total(candidate) >= current || !respectsFixedOrder(candidate, before)) {
            return false;
        }
        Collections.copy(order, candidate);
        return true;
    }

    private static boolean respectsFixedOrder(List<Integer> order, int[] before) {
        int visited = 0;
        for (int k = 1; k < order.size(); k++) {
            int place = order.get(k);
            if ((before[place] & ~visited) != 0) {
                return false;
            }
            visited |= 1 << (place - 1);
        }
        return true;
    }

    private static List<Integer> identity(int n) {
        List<Integer> order = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            order.add(i);
        }
        return order;
    }
}
