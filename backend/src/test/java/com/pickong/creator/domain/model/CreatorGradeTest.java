package com.pickong.creator.domain.model;

import static com.pickong.common.error.CommonErrorCode.INVALID_INPUT;
import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_FEE_RATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.creator.domain.CreatorDomainException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CreatorGradeTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T00:00:00Z");

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.30", "0.3000", "1"})
    void storesExactRatiosAtTheV39Scale(String raw) {
        var input = new BigDecimal(raw);
        var grade = CreatorGrade.create("등급", input, NOW);

        assertThat(grade.getId()).isNull();
        assertThat(grade.getName()).isEqualTo("등급");
        assertThat(grade.getFeeRate()).isEqualByComparingTo(input);
        assertThat(grade.getFeeRate().scale()).isEqualTo(2);
        assertThat(grade.getCreatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "1.01", "0.301", "0.005", "1.0001"})
    void rejectsRatiosOutsideTheRangeOrRequiringRounding(String raw) {
        assertThatThrownBy(() -> CreatorGrade.create("등급", new BigDecimal(raw), NOW))
                .isInstanceOfSatisfying(CreatorDomainException.class,
                        error -> assertThat(error.getReason()).isEqualTo(INVALID_FEE_RATE));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"\u00a0\u0085\u3000"})
    void requiresAGradeName(String name) {
        assertThatThrownBy(() -> CreatorGrade.create(name, new BigDecimal("0.30"), NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(INVALID_INPUT));
    }

    @Test
    void requiresAFeeAndRestoresThePersistedIdentity() {
        assertThatThrownBy(() -> CreatorGrade.create("등급", null, NOW))
                .isInstanceOfSatisfying(CreatorDomainException.class,
                        error -> assertThat(error.getReason()).isEqualTo(INVALID_FEE_RATE));
        var stored = CreatorGrade.restore(3L, "등급", new BigDecimal("0.30"), NOW);
        assertThat(stored.getId()).isEqualTo(3L);
        assertThat(stored.getFeeRate()).isEqualTo(new BigDecimal("0.30"));
        assertThat(stored.changeFeeRate(new BigDecimal("0.25")).getFeeRate()).isEqualByComparingTo("0.25");
        assertThat(stored.changeFeeRate(new BigDecimal("0.25")).getName()).isEqualTo("등급");
    }
}
