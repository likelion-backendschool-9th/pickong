package com.pickong.analytics.application.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** 지역 지도, 최근 활동, 시간대 분포 */
public final class AdminExplore {

    private AdminExplore() {
    }

    /** name은 places.region과 같은 "서울특별시 마포구" 형식. 값이 있는 지역만 */
    public record Region(String name, long feeds, long saves) {
    }

    /** geometry는 GeoJSON 문자열(Polygon 또는 MultiPolygon, 경도와 위도) */
    public record Shape(String code, String name, String geometry) {
    }

    public enum EventType {
        SIGNUP, FEED, COMMENT, REPORT
    }

    /** feedId는 게시물과 댓글일 때만 */
    public record Event(EventType type, OffsetDateTime at, String username, UUID feedId) {
    }

    /** dayOfWeek는 월요일 1부터 일요일 7까지, hour는 0부터 23까지 (한국 시간). 기록이 있는 칸만 */
    public record Cell(int dayOfWeek, int hour, long count) {
    }

    public record Heatmap(int days, List<Cell> cells) {
    }
}
