package com.pickong.admin.application.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class AdminLoginAttemptsTest {

    @Test
    void accountsSharingAProxyHaveSeparateBudgetsAndExpiry() {
        var now = new AtomicLong();
        var attempts = new AdminLoginAttempts(now::get);
        for (int i = 0; i < 10; i++) attempts.acquire("proxy", "operator");
        assertThatThrownBy(() -> attempts.acquire("another-peer", "OPERATOR"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(CommonErrorCode.TOO_MANY_REQUESTS);
        assertThatCode(() -> attempts.acquire("proxy", "other")).doesNotThrowAnyException();
        now.set(Duration.ofMinutes(1).toNanos());
        assertThatCode(() -> attempts.acquire("proxy", "operator")).doesNotThrowAnyException();
    }

    @Test
    void boundedBucketsAllowAnUnrelatedPeerWhenFull() {
        var attempts = new AdminLoginAttempts(() -> 0);
        for (int i = 0; i < 4096; i++) attempts.acquire("peer-" + i, "account-" + i);
        assertThatCode(() -> attempts.acquire("unrelated", "new-account")).doesNotThrowAnyException();
        for (int i = 0; i < 120; i++) attempts.acquire("busy-peer", "fresh-account-" + i);
        assertThatThrownBy(() -> attempts.acquire("busy-peer", "last"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(CommonErrorCode.TOO_MANY_REQUESTS);
    }
}
