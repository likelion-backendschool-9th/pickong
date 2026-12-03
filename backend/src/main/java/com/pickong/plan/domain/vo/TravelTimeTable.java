package com.pickong.plan.domain.vo;

import java.util.List;

/**
 * 일정 장소 사이 이동 시간 표(분). route 모듈의 결과를 plan의 말로 바꾼 것이라 plan 도메인은 route 타입을 모릅니다(backend_blueprint 5.1.1).
 * {@code minutes(i, j)}는 지금 목록의 i번째 장소에서 j번째 장소로 가는 시간입니다.
 */
public final class TravelTimeTable {

    private final int[][] minutes;
    private final boolean estimated;

    private TravelTimeTable(int[][] minutes, boolean estimated) {
        this.minutes = minutes;
        this.estimated = estimated;
    }

    /** n×n 표. 줄마다 길이가 n이 아니거나 음수가 있으면 IllegalArgumentException */
    public static TravelTimeTable of(List<List<Integer>> rows, boolean estimated) {
        int n = rows.size();
        int[][] copy = new int[n][];
        for (int i = 0; i < n; i++) {
            List<Integer> row = rows.get(i);
            if (row.size() != n) {
                throw new IllegalArgumentException("이동 시간 표는 정사각형이어야 합니다: " + i + "번째 줄 " + row.size() + "칸");
            }
            copy[i] = new int[n];
            for (int j = 0; j < n; j++) {
                int value = row.get(j);
                if (value < 0) {
                    throw new IllegalArgumentException("이동 시간은 음수일 수 없습니다: " + value);
                }
                copy[i][j] = value;
            }
        }
        return new TravelTimeTable(copy, estimated);
    }

    public int size() {
        return minutes.length;
    }

    public int minutes(int from, int to) {
        return minutes[from][to];
    }

    /** 이 순서로 다닐 때 이동 시간 합(분) */
    public int total(List<Integer> order) {
        int sum = 0;
        for (int k = 1; k < order.size(); k++) {
            sum += minutes[order.get(k - 1)][order.get(k)];
        }
        return sum;
    }

    /** 직선거리 어림값이 섞여 있으면 true */
    public boolean estimated() {
        return estimated;
    }
}
