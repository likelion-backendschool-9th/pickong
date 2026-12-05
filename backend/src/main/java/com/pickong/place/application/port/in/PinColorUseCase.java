package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.PinColorsResult;
import com.pickong.place.application.dto.UpdatePinColorsCommand;

/** 회원의 지도 핀 색 설정 (저장 핀 · 시스템 핀). 회원 id는 호출하는 쪽이 인증된 주체에서 꺼냅니다. */
public interface PinColorUseCase {

    /** 저장하지 않은 항목은 기본 색으로 채워 돌려줍니다. */
    PinColorsResult get(long userId);

    /**
     * 보낸 쪽(saved · system)만 바꾸고, 바뀐 전체 설정을 돌려줍니다.
     *
     * @throws com.pickong.common.error.BusinessException INVALID_PIN_COLORS: 둘 다 없거나, 보낸 쪽에 빠진 키 · 모르는 키 · 색이 있음
     */
    PinColorsResult update(UpdatePinColorsCommand command);

    /**
     * 회원의 핀 색 설정을 모두 지웁니다 (탈퇴 익명화). 이미 없으면 아무것도 하지 않습니다.
     * 부른 쪽 트랜잭션에 함께 참여하므로, 실패하면 익명화도 되돌아갑니다.
     */
    void deleteAllOf(long userId);
}
