package com.pickong.payment.adapter.out.external.pg;

import com.pickong.payment.application.dto.PaymentMode;
import org.springframework.core.env.Environment;

/** 테스트 키와 운영 키를 한 실행에서 섞지 않음. 예외 메시지와 모드에는 키 값을 넣지 않음 */
public final class TossKeyPolicy {
    private TossKeyPolicy() {
    }

    /** 앞자리만 봄. 없거나 둘 다 아니면 미설정 */
    public static PaymentMode mode(String secretKey) {
        if (secretKey == null || secretKey.isBlank()) {
            return PaymentMode.NOT_CONFIGURED;
        }
        if (secretKey.startsWith("live_sk")) {
            return PaymentMode.LIVE;
        }
        if (secretKey.startsWith("test_sk")) {
            return PaymentMode.TEST;
        }
        return PaymentMode.NOT_CONFIGURED;
    }

    public static void requireUsable(String secretKey, Environment environment) {
        boolean production = false;
        for (String profile : environment.getActiveProfiles()) {
            if ("prod".equals(profile)) {
                production = true;
                break;
            }
        }
        PaymentMode mode = mode(secretKey);
        if (mode == PaymentMode.TEST && !production) {
            return;
        }
        if (mode == PaymentMode.LIVE && production) {
            return;
        }
        throw new IllegalStateException(
                "TOSS_SECRET_KEY는 이 실행 환경과 맞지 않습니다. 테스트 환경은 test_sk, 운영 프로필 prod는 live_sk만 사용할 수 있습니다.");
    }
}
