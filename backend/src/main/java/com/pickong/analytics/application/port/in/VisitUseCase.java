package com.pickong.analytics.application.port.in;

import java.util.UUID;

public interface VisitUseCase {

    /** 오늘 방문을 남김. 같은 날 같은 브라우저와 회원은 한 번만 남고 처음 출처를 유지. userId는 비로그인이면 null */
    void record(UUID visitorId, Long userId, String source);

    /** 탈퇴 회원의 기록을 누구인지 알 수 없게 바꿈 */
    void anonymize(long userId);

    /** 보관 기간이 지난 기록 삭제. 지운 건수 */
    int purgeExpired();
}
