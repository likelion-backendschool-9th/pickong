package com.pickong.place.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 요일별 영업시간. Place 애그리거트 안에서만 다룹니다.
 * <p>dayOfWeek는 0=일 ~ 6=토입니다. 영업 시작은 해당 요일의 0~1439분이고,
 * 종료는 시작보다 최대 1440분 뒤입니다. 종료가 1440을 넘으면 익일입니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class BusinessHours {
    private Long id;
    private int dayOfWeek;
    private int openTime;
    private int closeTime;
    private boolean closed;
}
