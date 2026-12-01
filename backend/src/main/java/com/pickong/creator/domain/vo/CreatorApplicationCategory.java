package com.pickong.creator.domain.vo;

import com.pickong.creator.domain.CreatorDomainException;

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
        throw new CreatorDomainException(CreatorDomainException.Reason.INVALID_CATEGORY, "올바른 신청 분야를 선택해 주세요.");
    }
}
