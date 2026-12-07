package com.pickong.creator.adapter.in.web.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CreatorGradeRequestTest {

    @Test
    void requiresAnExplicitFeeRate() {
        assertThatThrownBy(() -> CreatorGradeRequest.create("{\"name\":\"기본\"}"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
        assertThatThrownBy(() -> CreatorGradeRequest.feeOnly("{}"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
    }

    @Test
    void readsTheNumericFeeWithoutADefault() {
        var request = CreatorGradeRequest.create("{\"name\":\"기본\",\"feeRate\":0.3}");
        assertThat(request.feeRate()).isEqualByComparingTo(new BigDecimal("0.3"));
    }
}
