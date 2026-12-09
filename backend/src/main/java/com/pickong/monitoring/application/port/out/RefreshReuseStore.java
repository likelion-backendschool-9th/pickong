package com.pickong.monitoring.application.port.out;

import java.time.LocalDate;
import java.util.List;

/** Refresh Token 재사용 일별 집계 저장소 (refresh_reuse_days) */
public interface RefreshReuseStore {

    /** (날짜, 결과, 원인, 경과 구간) 행의 건수를 1 늘립니다. 없으면 1로 만듭니다. */
    void increment(LocalDate day, String outcome, String reason, String elapsedBucket);

    /** 이 날짜부터(포함) 결과 · 원인 · 경과 구간별 합계 */
    List<Row> countsSince(LocalDate fromInclusive);

    /** 이 날짜보다 이전 행을 지웁니다. 지운 행 수 */
    int deleteBefore(LocalDate day);

    record Row(String outcome, String reason, String elapsedBucket, long count) {
    }
}
