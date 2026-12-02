package com.pickong.placeimport.domain.policy;

import com.pickong.placeimport.domain.vo.ImportFailure;

/**
 * 단계 재시도 기준. 시간 초과 · 429 · 5xx처럼 잠시 뒤 다시 하면 될 수 있는 실패만 한 번 더 합니다.
 * 차단 · 본문 없음 · 키 없음은 다시 해도 같으므로 바로 실패로 끝냅니다.
 * 재시도 횟수는 DB에 남기지 않고 실행 중인 메모리에서만 셉니다(blueprint 5.3.3).
 */
public final class ImportRetryPolicy {

    /** 처음 1번 + 재시도 1번 */
    public static final int MAX_ATTEMPTS = 2;

    private ImportRetryPolicy() {
    }

    /** @param attempt 방금 실패한 시도 번호 (1부터) */
    public static boolean shouldRetry(ImportFailure failure, int attempt) {
        return failure.retryable() && attempt < MAX_ATTEMPTS;
    }
}
