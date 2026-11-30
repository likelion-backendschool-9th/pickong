package com.pickong.media.application.dto;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.util.regex.Pattern;

public final class AdminMediaId {

    private static final Pattern DECIMAL = Pattern.compile("[1-9][0-9]{0,18}");

    private AdminMediaId() {
    }

    public static long parse(String value) {
        if (value == null || !DECIMAL.matcher(value).matches()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }
}
