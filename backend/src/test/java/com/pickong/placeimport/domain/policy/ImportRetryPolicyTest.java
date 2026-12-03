package com.pickong.placeimport.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.placeimport.domain.vo.ImportFailure;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImportRetryPolicyTest {

    private static final Duration BASE = Duration.ofSeconds(2);

    @Test
    @DisplayName("서버가 붐비면 2 · 5 · 10초 기다리며 3번 더, 그다음은 포기")
    void busy() {
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.EXTRACTION_BUSY, 1, BASE)).contains(Duration.ofSeconds(2));
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.EXTRACTION_BUSY, 2, BASE)).contains(Duration.ofSeconds(5));
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.EXTRACTION_BUSY, 3, BASE)).contains(Duration.ofSeconds(10));
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.EXTRACTION_BUSY, 4, BASE)).isEmpty();
    }

    @Test
    @DisplayName("그 밖에 재시도할 실패는 기본 대기 뒤 1번만")
    void retryOnce() {
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.EXTRACTION_FAILED, 1, BASE)).contains(BASE);
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.EXTRACTION_FAILED, 2, BASE)).isEmpty();
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.SOURCE_UNREACHABLE, 1, BASE)).contains(BASE);
    }

    @Test
    @DisplayName("다시 해도 같은 실패는 재시도하지 않음")
    void noRetry() {
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.SOURCE_BLOCKED, 1, BASE)).isEmpty();
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.CONTENT_EMPTY, 1, BASE)).isEmpty();
        assertThat(ImportRetryPolicy.retryDelay(ImportFailure.EXTRACTION_UNAVAILABLE, 1, BASE)).isEmpty();
    }
}
