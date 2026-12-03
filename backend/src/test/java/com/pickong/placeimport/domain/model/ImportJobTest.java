package com.pickong.placeimport.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.placeimport.domain.vo.ImportFailure;
import com.pickong.placeimport.domain.vo.ImportJobStatus;
import com.pickong.placeimport.domain.vo.ImportSource;
import com.pickong.placeimport.domain.vo.ImportStep;
import com.pickong.placeimport.domain.vo.NormalizedUrl;
import com.pickong.placeimport.domain.vo.SourcePlatform;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImportJobTest {

    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 2, 10, 0, 0, 0, ZoneOffset.UTC);
    private static final ImportSource URL = ImportSource.url("https://example.com/a",
            new NormalizedUrl("https://example.com/a", SourcePlatform.WEB));

    @Test
    @DisplayName("단계는 앞으로만, 성공하면 마지막 단계의 DONE")
    void advanceAndSucceed() {
        ImportJob job = ImportJob.start(1L, URL, NOW);
        job.advanceTo(ImportStep.FETCH);
        job.advanceTo(ImportStep.MATCH);

        assertThatThrownBy(() -> job.advanceTo(ImportStep.EXTRACT)).isInstanceOf(IllegalStateException.class);

        job.succeed(NOW);
        assertThat(job.getStatus()).isEqualTo(ImportJobStatus.DONE);
        assertThat(job.getStep()).isEqualTo(ImportStep.TOTAL);
        assertThat(job.getFinishedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("끝난 작업은 바뀌지 않음: 다시 실패 · 진행 불가, 그만두기는 false")
    void finishedIsFinal() {
        ImportJob job = ImportJob.start(1L, URL, NOW);
        job.fail(ImportFailure.CONTENT_EMPTY, NOW);

        assertThat(job.getFailure()).isEqualTo(ImportFailure.CONTENT_EMPTY);
        assertThatThrownBy(() -> job.fail(ImportFailure.UNKNOWN, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> job.advanceTo(ImportStep.FETCH)).isInstanceOf(IllegalStateException.class);
        assertThat(job.cancel(NOW)).isFalse();
        assertThat(job.getStatus()).isEqualTo(ImportJobStatus.FAILED);
    }

    @Test
    @DisplayName("진행 중이면 그만둘 수 있음")
    void cancel() {
        ImportJob job = ImportJob.start(1L, ImportSource.text("본문"), NOW);

        assertThat(job.cancel(NOW)).isTrue();
        assertThat(job.getStatus()).isEqualTo(ImportJobStatus.CANCELED);
        assertThat(job.isOwnedBy(1L)).isTrue();
        assertThat(job.isOwnedBy(2L)).isFalse();
    }

    @Test
    @DisplayName("결과 재사용 작업은 처음부터 DONE이고 링크만 가능")
    void fromCache() {
        ImportJob job = ImportJob.fromCache(1L, URL, NOW);

        assertThat(job.getStatus()).isEqualTo(ImportJobStatus.DONE);
        assertThat(job.isCacheHit()).isTrue();
        assertThatThrownBy(() -> ImportJob.fromCache(1L, ImportSource.text("본문"), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
