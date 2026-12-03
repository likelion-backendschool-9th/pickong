package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.media.application.dto.CleanupResult;
import com.pickong.media.application.port.out.OrphanMediaQueryPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 저장 장소 사진 정리의 배치 · 최대 개수 · 실패 처리 (#307). 실제 SQL과 삭제는 SavedPlacePhotoCleanupIntegrationTest */
class SavedPlacePhotoCleanupServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T19:00:00Z");

    /** id 오름차순 후보 목록에서 afterId 다음부터 limit만큼 돌려주고, 받은 기준 시각과 호출을 기록하는 가짜 */
    private static final class FakeOrphans implements OrphanMediaQueryPort {
        final List<Long> ids;
        final List<OffsetDateTime> cutoffs = new ArrayList<>();
        final List<Integer> limits = new ArrayList<>();

        FakeOrphans(List<Long> ids) {
            this.ids = ids;
        }

        @Override
        public List<Long> findOrphanSavedPlaceMediaIds(OffsetDateTime createdBefore, long afterId, int limit) {
            cutoffs.add(createdBefore);
            limits.add(limit);
            return ids.stream().filter(id -> id > afterId).limit(limit).toList();
        }

        @Override
        public List<Long> findOrphanFeedMediaIds(OffsetDateTime createdBefore, long afterId, int limit) {
            throw new UnsupportedOperationException("저장 장소 사진 정리는 게시물 사진을 고르지 않음");
        }
    }

    private final OrphanSavedPlacePhotoDeleter deleter = mock(OrphanSavedPlacePhotoDeleter.class);

    private SavedPlacePhotoCleanupService service(FakeOrphans orphans, int batchSize, int maxPerRun) {
        return new SavedPlacePhotoCleanupService(orphans, deleter,
                new SavedPlacePhotoCleanupProperties(Duration.ofHours(24), batchSize, maxPerRun), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("유예 시간(24시간) 전에 만든 사진만 고르고, 배치마다 이어서 골라 모두 지움")
    void cleansAllInBatches() {
        FakeOrphans orphans = new FakeOrphans(List.of(1L, 2L, 3L, 4L, 5L));
        given(deleter.deleteIfOrphan(anyLong())).willReturn(true);

        CleanupResult result = service(orphans, 2, 1000).cleanUp();

        assertThat(result).isEqualTo(new CleanupResult(5, 0, 0));
        assertThat(orphans.cutoffs).allMatch(c -> c.toInstant().equals(NOW.minus(Duration.ofHours(24))));
        assertThat(orphans.limits).containsExactly(2, 2, 2, 2); // 마지막은 빈 결과로 끝
    }

    @Test
    @DisplayName("한 번 실행에 최대 개수까지만 다루고 나머지는 다음 실행으로 (마지막 배치는 남은 수만큼만 고름)")
    void respectsMaxPerRun() {
        FakeOrphans orphans = new FakeOrphans(LongStream.rangeClosed(1, 10).boxed().toList());
        given(deleter.deleteIfOrphan(anyLong())).willReturn(true);

        CleanupResult result = service(orphans, 4, 6).cleanUp();

        assertThat(result.deleted()).isEqualTo(6);
        assertThat(orphans.limits).containsExactly(4, 2);
        verify(deleter, never()).deleteIfOrphan(7L);
    }

    @Test
    @DisplayName("한 장이 실패해도 나머지는 계속하고, 실패 · 건너뜀을 따로 셈. 실패한 사진을 같은 실행에서 다시 고르지 않음")
    void continuesAfterFailure() {
        FakeOrphans orphans = new FakeOrphans(List.of(1L, 2L, 3L));
        given(deleter.deleteIfOrphan(1L)).willThrow(new IllegalStateException("저장소 실패 흉내"));
        given(deleter.deleteIfOrphan(2L)).willReturn(false);
        given(deleter.deleteIfOrphan(3L)).willReturn(true);

        CleanupResult result = service(orphans, 1, 1000).cleanUp();

        assertThat(result).isEqualTo(new CleanupResult(1, 1, 1));
        assertThat(orphans.limits).hasSize(4); // 1 · 2 · 3 · 빈 결과, 실패한 1을 다시 고르지 않음
    }

    @Test
    @DisplayName("정리할 사진이 없으면 아무것도 지우지 않음 (여러 번 돌아도 됨)")
    void nothingToDo() {
        CleanupResult result = service(new FakeOrphans(List.of()), 100, 1000).cleanUp();

        assertThat(result).isEqualTo(new CleanupResult(0, 0, 0));
        verify(deleter, never()).deleteIfOrphan(anyLong());
    }
}
