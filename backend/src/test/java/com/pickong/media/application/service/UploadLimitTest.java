package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.media.domain.model.UploadLimit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UploadLimitTest {

    @Test
    @DisplayName("상한 직전까지는 발급하고, 상한에 닿으면 막음 (10분 30번, 24시간 200번)")
    void boundaries() {
        assertThatCode(() -> UploadLimit.SHORT.ensureAllows(29)).doesNotThrowAnyException();
        assertThatThrownBy(() -> UploadLimit.SHORT.ensureAllows(30)).isInstanceOf(BusinessException.class);
        assertThatCode(() -> UploadLimit.DAILY.ensureAllows(199)).doesNotThrowAnyException();
        assertThatThrownBy(() -> UploadLimit.DAILY.ensureAllows(200)).isInstanceOf(BusinessException.class);
    }
}
