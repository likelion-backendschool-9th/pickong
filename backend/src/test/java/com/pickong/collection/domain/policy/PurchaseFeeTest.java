package com.pickong.collection.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PurchaseFeeTest {

    @Test
    void roundsHalfUpToWon() {
        assertThat(PurchaseFee.amount(1500, new BigDecimal("0.333"))).isEqualTo(500);
        assertThat(PurchaseFee.amount(1500, new BigDecimal("0.33"))).isEqualTo(495);
        assertThat(PurchaseFee.amount(1900, BigDecimal.ZERO)).isZero();
        assertThat(PurchaseFee.amount(1900, BigDecimal.ONE)).isEqualTo(1900);
    }
}
