package com.pickong.placeimport.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pickong.place.application.port.in.PlaceSearchUseCase;
import com.pickong.placeimport.application.dto.GeocodeResult;
import com.pickong.placeimport.application.port.out.AddressGeocodePort;
import com.pickong.placeimport.domain.vo.ExtractedCandidate;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 좌표 변환이 느리거나 안 될 때 작업이 길어지지 않는지 (#336 재리뷰). 우리 DB에 없는 후보만 만들어 모두 좌표 변환 대상입니다. */
class ImportCandidateMatcherTest {

    private final PlaceSearchUseCase places = mock(PlaceSearchUseCase.class);
    private final AddressGeocodePort geocoder = mock(AddressGeocodePort.class);

    @Test
    @DisplayName("좌표 변환이 연속 3번 안 되면(API 오류) 남은 후보는 부르지 않고 좌표 없이 둠")
    void stopsAfterConsecutiveFailures() {
        when(places.searchByName(anyString(), anyInt())).thenReturn(List.of());
        when(geocoder.geocode(anyString())).thenThrow(new IllegalStateException("down"));

        var result = new ImportCandidateMatcher(places, geocoder).match(candidates(6));

        verify(geocoder, times(ImportCandidateMatcher.MAX_CONSECUTIVE_FAILURES)).geocode(anyString());
        assertThat(result).hasSize(6).allMatch(c -> c.geocodedLocation() == null);
    }

    @Test
    @DisplayName("못 찾음 · 여러 곳은 실패로 세지 않음")
    void notFoundIsNotFailure() {
        when(places.searchByName(anyString(), anyInt())).thenReturn(List.of());
        when(geocoder.geocode(anyString())).thenReturn(GeocodeResult.of(GeocodeResult.Status.NOT_FOUND));

        new ImportCandidateMatcher(places, geocoder).match(candidates(5));

        verify(geocoder, times(5)).geocode(anyString());
    }

    @Test
    @DisplayName("시간 예산이 지나면 남은 후보는 부르지 않음")
    void stopsAtBudget() {
        when(places.searchByName(anyString(), anyInt())).thenReturn(List.of());
        AtomicLong now = new AtomicLong();
        // 한 번 부를 때마다 10초가 지난 것처럼: 예산 30초면 3번까지 부름
        when(geocoder.geocode(anyString())).thenAnswer(inv -> {
            now.addAndGet(Duration.ofSeconds(10).toNanos());
            return GeocodeResult.of(GeocodeResult.Status.NOT_FOUND);
        });

        new ImportCandidateMatcher(places, geocoder, Duration.ofSeconds(30), now::get).match(candidates(6));

        verify(geocoder, times(3)).geocode(anyString());
    }

    private static List<ExtractedCandidate> candidates(int n) {
        return IntStream.rangeClosed(1, n)
                .mapToObj(i -> new ExtractedCandidate("가게" + i, "서울특별시 성동구 성수이로 " + i, "성수동", null))
                .toList();
    }
}
