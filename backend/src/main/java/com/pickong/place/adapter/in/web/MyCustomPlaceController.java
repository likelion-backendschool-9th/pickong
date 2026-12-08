package com.pickong.place.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.adapter.in.web.response.MyCustomPlaceResponse;
import com.pickong.place.application.port.in.CustomPlaceUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 직접 등록한 장소 관리 화면(/places/mine)의 목록 (#506).
 * 등록(POST /places)은 내 지도 저장과 함께 해야 해서 savedplace {@code MyPlaceController}에 있습니다.
 */
@RestController
@RequestMapping("/me/places")
public class MyCustomPlaceController {

    private final CustomPlaceUseCase customPlaces;

    public MyCustomPlaceController(CustomPlaceUseCase customPlaces) {
        this.customPlaces = customPlaces;
    }

    /** GET /api/v1/me/places — 내가 만든 삭제되지 않은 CUSTOM 장소, 최신순. 없으면 빈 배열 */
    @GetMapping
    public List<MyCustomPlaceResponse> list(@CurrentUser LoginUser user) {
        return customPlaces.listMine(userId(user)).stream().map(MyCustomPlaceResponse::from).toList();
    }

    private static long userId(LoginUser user) {
        if (user == null || user.userId() == null || user.userId() <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return user.userId();
    }
}
