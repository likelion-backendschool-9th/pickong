package com.pickong.placeimport.domain.policy;

import com.pickong.placeimport.domain.vo.ImportFailure;
import java.time.Duration;
import java.util.Optional;

/**
 * 단계 재시도 기준. 잠시 뒤 다시 하면 될 수 있는 실패만 다시 하고, 차단 · 본문 없음 · 키 없음은 바로 실패로 끝냅니다.
 * <ul>
 *   <li>LLM 서버가 붐빔(EXTRACTION_BUSY): 기본 대기 × 1 → × 2.5 → × 5 (기본 2초면 2 · 5 · 10초)로 최대 3번 더</li>
 *   <li>그 밖에 재시도할 실패(시간 초과 · 5xx · 응답 형식 오류 · 링크 연결 실패): 기본 대기 뒤 1번 더</li>
 * </ul>
 * 재시도 횟수는 DB에 남기지 않고 실행 중인 메모리에서만 셉니다(blueprint 5.3.3).
 */
public final class ImportRetryPolicy {

    /** 붐빌 때 n번째 재시도 전 대기 배수 (기본 대기 × 배수) */
    private static final double[] BUSY_BACKOFF = {1, 2.5, 5};

    private ImportRetryPolicy() {
    }

    /**
     * @param attempt     방금 실패한 시도 번호 (1부터)
     * @param baseBackoff 기본 대기 시간 (설정 pickong.place-import.retry-backoff)
     * @return 다시 할 때 기다릴 시간. 다시 하지 않으면 빈 값
     */
    public static Optional<Duration> retryDelay(ImportFailure failure, int attempt, Duration baseBackoff) {
        if (!failure.retryable() || attempt < 1) {
            return Optional.empty();
        }
        if (failure == ImportFailure.EXTRACTION_BUSY) {
            return attempt <= BUSY_BACKOFF.length
                    ? Optional.of(Duration.ofMillis(Math.round(baseBackoff.toMillis() * BUSY_BACKOFF[attempt - 1])))
                    : Optional.empty();
        }
        return attempt == 1 ? Optional.of(baseBackoff) : Optional.empty();
    }
}
