package com.pickong.payment.adapter.out.external.pg;

import org.springframework.core.env.Environment;

/** 테스트 키와 운영 키를 한 실행에서 섞지 않습니다. 예외 메시지에는 키 값을 넣지 않습니다. */
public final class TossKeyPolicy {
    private TossKeyPolicy() {
    }

    public static void requireUsable(String secretKey, Environment environment) {
        boolean production = false;
        for (String profile : environment.getActiveProfiles()) {
            if ("prod".equals(profile)) {
                production = true;
                break;
            }
        }
        if (secretKey.startsWith("test_sk") && !production) {
            return;
        }
        if (secretKey.startsWith("live_sk") && production) {
            return;
        }
        throw new IllegalStateException(
                "TOSS_SECRET_KEY는 이 실행 환경과 맞지 않습니다. 테스트 환경은 test_sk, 운영 프로필 prod는 live_sk만 사용할 수 있습니다.");
    }
}
