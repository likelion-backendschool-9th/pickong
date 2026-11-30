package com.pickong.place.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.adapter.in.web.request.UpdatePinColorsRequest;
import com.pickong.place.adapter.in.web.response.PinColorsResponse;
import com.pickong.place.application.dto.UpdatePinColorsCommand;
import com.pickong.place.application.port.in.PinColorUseCase;
import com.pickong.place.domain.PlaceErrorCode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 지도 핀 색 설정. 저장 핀은 방문 상태별, 시스템 핀(SYSTEM 장소)은 카테고리별 팔레트 색입니다.
 * PUT은 보낸 쪽(saved · system)만 바꾸고, 응답은 GET과 같은 전체 설정입니다.
 */
@RestController
@RequestMapping("/me/pin-colors")
public class PinColorController {

    private final PinColorUseCase pinColors;

    public PinColorController(PinColorUseCase pinColors) {
        this.pinColors = pinColors;
    }

    @GetMapping
    public PinColorsResponse get(@CurrentUser LoginUser user) {
        return PinColorsResponse.from(pinColors.get(userId(user)));
    }

    @PutMapping
    public PinColorsResponse update(@CurrentUser LoginUser user,
            @RequestBody(required = false) UpdatePinColorsRequest request) {
        long userId = userId(user);
        if (request == null) {
            throw new BusinessException(PlaceErrorCode.INVALID_PIN_COLORS);
        }
        return PinColorsResponse.from(pinColors.update(new UpdatePinColorsCommand(userId, request.saved(), request.system())));
    }

    private static long userId(LoginUser user) {
        if (user == null || user.userId() == null || user.userId() <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return user.userId();
    }
}
