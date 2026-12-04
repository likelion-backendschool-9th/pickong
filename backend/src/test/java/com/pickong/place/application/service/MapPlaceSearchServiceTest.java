package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.port.in.MapPlaceSearchUseCase;
import com.pickong.place.application.port.out.MapPlaceSearchPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 검색어가 비었을 때 조회하지 않는지만 봅니다. 순위 · 초성 · 거리는 통합 테스트입니다. */
class MapPlaceSearchServiceTest {

    @Test
    @DisplayName("검색어가 없거나 공백만 있으면 조회하지 않음")
    void blankQuery() {
        MapPlaceSearchPort port = mock(MapPlaceSearchPort.class);
        MapPlaceSearchService service = new MapPlaceSearchService(port);

        assertThat(service.search(1L, null, null)).isEmpty();
        assertThat(service.search(1L, "   ", null)).isEmpty();
        assertThat(service.search(1L, "\n\t", new GeoPoint(37.5, 127.0))).isEmpty();
        verifyNoInteractions(port);
    }

    @Test
    @DisplayName("앞뒤 공백을 빼고 최대 20곳으로 조회함")
    void stripsAndLimits() {
        MapPlaceSearchPort port = mock(MapPlaceSearchPort.class);
        MapPlaceSearchService service = new MapPlaceSearchService(port);
        GeoPoint center = new GeoPoint(37.5, 127.0);

        service.search(7L, "  스타벅스  ", center);
        verify(port).search(eq(7L), eq("스타벅스"), eq(center), eq(MapPlaceSearchUseCase.MAX_RESULTS));

        service.search(null, "스타벅스", null);
        verify(port).search(isNull(), eq("스타벅스"), isNull(), eq(MapPlaceSearchUseCase.MAX_RESULTS));
    }
}
