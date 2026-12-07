package com.pickong.payment.adapter.out.external.pg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.payment.application.dto.PaymentMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class TossKeyPolicyTest {

    @Test
    @DisplayName("키 앞자리만 보고, 값 자체는 모드에 담지 않는다")
    void classifiesByPrefix() {
        assertThat(TossKeyPolicy.mode(null)).isEqualTo(PaymentMode.NOT_CONFIGURED);
        assertThat(TossKeyPolicy.mode("  ")).isEqualTo(PaymentMode.NOT_CONFIGURED);
        assertThat(TossKeyPolicy.mode("test_sk_unit")).isEqualTo(PaymentMode.TEST);
        assertThat(TossKeyPolicy.mode("live_sk_unit")).isEqualTo(PaymentMode.LIVE);
        assertThat(TossKeyPolicy.mode("test_gsk_unit")).isEqualTo(PaymentMode.NOT_CONFIGURED);
        assertThat(PaymentMode.TEST.name()).doesNotContain("unit");
    }

    @Test
    @DisplayName("운영에 테스트 키여도 모드는 TEST이고, 기동 검사는 그대로 거절한다")
    void modeDoesNotThrowWhenTheKeyDoesNotMatchTheProfile() {
        MockEnvironment production = new MockEnvironment();
        production.setActiveProfiles("prod");
        assertThat(TossKeyPolicy.mode("test_sk_unit")).isEqualTo(PaymentMode.TEST);
        assertThatThrownBy(() -> TossKeyPolicy.requireUsable("test_sk_unit", production))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("test_sk_unit");
    }
}
