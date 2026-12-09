package com.pickong.monitoring.domain;

/**
 * 폐기된 Refresh Token이 다시 오기까지 걸린 시간 구간(#540). 재시도 유예(30초)를 늘리면 몇 건이 살아나는지 읽기 위한 것입니다.
 * 각 구간은 아래 경계를 포함하고 위 경계를 포함하지 않습니다(예: 정확히 30초는 {@link #UNDER_5M}).
 */
public enum ElapsedBucket {
    /** 30초 미만 (지금 유예 안) */
    UNDER_30S,
    /** 30초 ~ 5분 */
    UNDER_5M,
    /** 5분 ~ 1시간 */
    UNDER_1H,
    /** 1시간 ~ 1일 */
    UNDER_1D,
    /** 1일 이상 */
    OVER_1D;

    public static ElapsedBucket of(long seconds) {
        if (seconds < 30) {
            return UNDER_30S;
        }
        if (seconds < 5 * 60) {
            return UNDER_5M;
        }
        if (seconds < 60 * 60) {
            return UNDER_1H;
        }
        if (seconds < 24 * 60 * 60) {
            return UNDER_1D;
        }
        return OVER_1D;
    }
}
