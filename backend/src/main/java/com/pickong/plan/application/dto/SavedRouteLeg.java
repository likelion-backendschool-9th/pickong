package com.pickong.plan.application.dto;

import com.pickong.common.domain.GeoPoint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 일정에 저장한 실제 도보 구간 하나 (#418). 일정 조회에서는 지금 순서의 이어지는 쌍만, 그 순서 방향으로 줍니다.
 *
 * @param path 출발 항목에서 도착 항목까지 걷는 길 좌표
 */
public record SavedRouteLeg(long fromItemId, long toItemId, int minutes, int meters, List<GeoPoint> path) {

    public SavedRouteLeg {
        path = List.copyOf(path);
    }

    /** 반대 방향(경로만 뒤집음) */
    public SavedRouteLeg reversed() {
        List<GeoPoint> back = new ArrayList<>(path);
        Collections.reverse(back);
        return new SavedRouteLeg(toItemId, fromItemId, minutes, meters, back);
    }
}
