package com.pickong.creator.domain.vo;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;

public enum CreatorApplicationCategory {
    CAFE,
    FOOD,
    TRAVEL,
    CULTURE,
    ETC;

    public static CreatorApplicationCategory parse(String value) {
        if (value != null) {
            for (CreatorApplicationCategory category : values()) {
                if (category.name().equals(value)) {
                    return category;
                }
            }
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
