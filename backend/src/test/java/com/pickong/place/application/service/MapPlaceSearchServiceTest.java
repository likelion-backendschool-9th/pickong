package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.common.domain.BoundingBox;
import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.dto.BuildingScope;
import com.pickong.place.application.port.in.MapPlaceSearchUseCase;
import com.pickong.place.application.port.out.MapPlaceSearchPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** 검색어가 비었을 때 조회하지 않는지와 건물 범위를 넘기는 모양을 봅니다. 순위 · 초성 · 거리 · 건물 조건 SQL은 통합 테스트입니다. */
class MapPlaceSearchServiceTest {

    @Test
    @DisplayName("검색어가 없거나 공백만 있으면 조회하지 않음")
    void blankQuery() {
        MapPlaceSearchPort port = mock(MapPlaceSearchPort.class);
        MapPlaceSearchService service = new MapPlaceSearchService(port);

        BuildingScope building = new BuildingScope("올림픽로 300", new BoundingBox(127.10, 37.51, 127.11, 37.52));

        assertThat(service.search(1L, null, null, null)).isEmpty();
        assertThat(service.search(1L, "   ", null, null)).isEmpty();
        assertThat(service.search(1L, "\n\t", new GeoPoint(37.5, 127.0), null)).isEmpty();
        assertThat(service.search(1L, " ", null, building)).isEmpty();
        verifyNoInteractions(port);
    }

    @Test
    @DisplayName("앞뒤 공백을 빼고 최대 20곳으로 조회함")
    void stripsAndLimits() {
        MapPlaceSearchPort port = mock(MapPlaceSearchPort.class);
        MapPlaceSearchService service = new MapPlaceSearchService(port);
        GeoPoint center = new GeoPoint(37.5, 127.0);

        service.search(7L, "  스타벅스  ", center, null);
        verify(port).search(eq(7L), eq("스타벅스"), eq(center), isNull(), isNull(),
                eq(MapPlaceSearchUseCase.MAX_RESULTS));

        service.search(null, "스타벅스", null, null);
        verify(port).search(isNull(), eq("스타벅스"), isNull(), isNull(), isNull(),
                eq(MapPlaceSearchUseCase.MAX_RESULTS));
    }

    @Test
    @DisplayName("건물 범위가 있으면 주소와, 사방으로 10m 넓힌 영역을 넘김")
    void buildingScope() {
        MapPlaceSearchPort port = mock(MapPlaceSearchPort.class);
        MapPlaceSearchService service = new MapPlaceSearchService(port);
        BoundingBox box = new BoundingBox(127.1000, 37.5100, 127.1010, 37.5110);

        service.search(7L, "카페", null, new BuildingScope(" 올림픽로 300 ", box));

        ArgumentCaptor<BoundingBox> area = ArgumentCaptor.forClass(BoundingBox.class);
        verify(port).search(eq(7L), eq("카페"), isNull(), eq("올림픽로 300"), area.capture(),
                eq(MapPlaceSearchUseCase.MAX_RESULTS));
        BoundingBox expanded = area.getValue();
        // 넓힌 만큼이 10m 이상이고 10m보다 크게 넓지 않음
        assertThat(BoundingBox.distanceMeters(box.south(), box.west(), expanded.south(), box.west()))
                .isBetween(9.999, 10.01);
        assertThat(BoundingBox.distanceMeters(box.north(), box.east(), expanded.north(), box.east()))
                .isBetween(9.999, 10.01);
        assertThat(BoundingBox.distanceMeters(box.north(), box.west(), box.north(), expanded.west()))
                .isBetween(9.999, 10.01);
        assertThat(BoundingBox.distanceMeters(box.south(), box.east(), box.south(), expanded.east()))
                .isBetween(9.999, 10.01);
    }

    @Test
    @DisplayName("넓힌 영역은 좌표 범위를 넘지 않음")
    void expandClampsToWorld() {
        BoundingBox expanded = MapPlaceSearchService.expand(new BoundingBox(-180, -90, 180, 90), 10);

        assertThat(expanded).isEqualTo(new BoundingBox(-180, -90, 180, 90));
    }
}
