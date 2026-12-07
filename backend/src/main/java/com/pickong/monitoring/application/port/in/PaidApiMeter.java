package com.pickong.monitoring.application.port.in;

import java.util.Optional;

/** 외부 HTTP 호출 직전에 사용량을 예약합니다. */
public interface PaidApiMeter {
    String GEMINI = "gemini";
    String KAKAO_WALK = "kakao-walk";

    record Attempt(String apiId, String month) {}

    /** 차단되면 호출이 없고 사용량도 증가하지 않습니다. */
    Optional<Attempt> acquire(String apiId);

    /** 실패 시각과 무관하게 요청을 보낸 달에 기록합니다. */
    void recordFailure(Attempt attempt);
}
