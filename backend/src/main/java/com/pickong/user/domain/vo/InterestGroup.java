package com.pickong.user.domain.vo;

/**
 * 관심사 묶음(#595). 묶음마다 고를 수 있는 최소 · 최대 개수가 있음
 * 개수는 목록 API로 화면에 그대로 내려가서, 바꿀 때 서버만 고치면 됨 (최대는 늘리기 쉽고 줄이기 어려워 작게 시작함)
 */
public enum InterestGroup {

    /** 어떤 곳을 좋아하는지. 가입 때 필수이고 피드 추천에 바로 씀 */
    PLACE(1, 3),
    /** 어떤 분위기를 좋아하는지. 지금은 저장만 함 */
    MOOD(0, 3),
    /** 누구와 가는지. 지금은 저장만 함 */
    COMPANION(0, 3),
    /** 어떻게 다니는지(코스 스타일). 지금은 저장만 함 */
    COURSE_STYLE(0, 3);

    private final int min;
    private final int max;

    InterestGroup(int min, int max) {
        this.min = min;
        this.max = max;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }
}
