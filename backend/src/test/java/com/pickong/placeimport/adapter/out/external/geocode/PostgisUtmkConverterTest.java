package com.pickong.placeimport.adapter.out.external.geocode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.domain.GeoPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * UTM-K(EPSG:5179) → WGS84 변환을 실제 PostGIS로 확인합니다. 다른 통합 테스트와 같은 Spring 컨텍스트를 씁니다.
 * <p>EPSG:5179의 원점은 정의상 위도 38° · 경도 127.5°이고 평면좌표 (X 1,000,000 · Y 2,000,000)입니다.
 * 위도와 경도 값이 서로 달라서 순서가 뒤바뀌면 바로 드러납니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PostgisUtmkConverterTest {

    @Autowired
    PostgisUtmkConverter converter;

    @Test
    @DisplayName("UTM-K 원점 (1,000,000, 2,000,000) → 위도 38 · 경도 127.5 (순서가 뒤바뀌지 않음)")
    void origin() {
        GeoPoint point = converter.toWgs84(1_000_000, 2_000_000).orElseThrow();

        assertThat(point.latitude()).isCloseTo(38.0, within(1e-7));
        assertThat(point.longitude()).isCloseTo(127.5, within(1e-7));
    }

    @Test
    @DisplayName("동쪽(X)으로 가면 경도가, 북쪽(Y)으로 가면 위도가 커짐")
    void axes() {
        GeoPoint origin = converter.toWgs84(1_000_000, 2_000_000).orElseThrow();
        GeoPoint east = converter.toWgs84(1_010_000, 2_000_000).orElseThrow();
        GeoPoint north = converter.toWgs84(1_000_000, 2_010_000).orElseThrow();

        assertThat(east.longitude()).isGreaterThan(origin.longitude());
        assertThat(east.latitude()).isCloseTo(origin.latitude(), within(0.01));
        assertThat(north.latitude()).isGreaterThan(origin.latitude());
        assertThat(north.longitude()).isCloseTo(origin.longitude(), within(0.01));
    }

    @Test
    @DisplayName("한국 범위를 벗어나는 결과(좌표계를 잘못 안 경우)는 버림")
    void outsideKorea() {
        assertThat(converter.toWgs84(127.0, 37.5)).isEmpty();
        assertThat(converter.toWgs84(Double.NaN, 2_000_000)).isEmpty();
    }
}
