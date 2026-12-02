package com.pickong.collection.domain.vo;

import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;

/**
 * 컬렉션 지도 핀 색. 프론트 PinColor와 같은 값이고, DB는 collections.pin_color (V52 CHECK와 같은 목록)입니다.
 */
public enum PinColor {
    LIME,
    GREEN,
    BROWN;

    /** 정하지 않았을 때 쓰는 색 (ERD · DB 기본값과 같음) */
    public static final PinColor DEFAULT = GREEN;

    /**
     * 요청 값을 핀 색으로 바꿉니다. null이면 기본 색입니다.
     *
     * @throws BusinessException 400 INVALID_PIN_COLOR — 목록에 없는 값
     */
    public static PinColor fromNullable(String raw) {
        if (raw == null) {
            return DEFAULT;
        }
        for (PinColor color : values()) {
            if (color.name().equals(raw)) {
                return color;
            }
        }
        throw new BusinessException(CollectionErrorCode.INVALID_PIN_COLOR);
    }
}
