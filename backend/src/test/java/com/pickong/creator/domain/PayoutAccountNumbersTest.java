package com.pickong.creator.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PayoutAccountNumbersTest {

    @Test
    void masksAllButTheLastFourDigits() {
        assertThat(PayoutAccountNumbers.mask("1234567890")).isEqualTo("******7890");
        assertThat(PayoutAccountNumbers.mask("1234")).isEqualTo("****");
        assertThat(PayoutAccountNumbers.mask("")).isEmpty();
    }
}
