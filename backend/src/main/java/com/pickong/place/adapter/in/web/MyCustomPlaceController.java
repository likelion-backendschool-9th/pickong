package com.pickong.place.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.adapter.in.web.request.UpdateMyPlaceRequest;
import com.pickong.place.adapter.in.web.response.MyCustomPlaceResponse;
import com.pickong.place.application.dto.UpdateCustomPlaceCommand;
import com.pickong.place.application.port.in.CustomPlaceUseCase;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 직접 등록한 장소 관리 화면(/places/mine)의 목록 (#506) · 수정 (#507).
 * 등록(POST /places)은 내 지도 저장과 함께 해야 해서 savedplace {@code MyPlaceController}에 있습니다.
 */
@RestController
public class MyCustomPlaceController {

    private final CustomPlaceUseCase customPlaces;

    public MyCustomPlaceController(CustomPlaceUseCase customPlaces) {
        this.customPlaces = customPlaces;
    }

    /** GET /api/v1/me/places — 내가 만든 삭제되지 않은 CUSTOM 장소, 최신순. 없으면 빈 배열 */
    @GetMapping("/me/places")
    public List<MyCustomPlaceResponse> list(@CurrentUser LoginUser user) {
        return customPlaces.listMine(userId(user)).stream().map(MyCustomPlaceResponse::from).toList();
    }

    /**
     * PATCH /api/v1/places/{placeId} — 본문 {@code {"name","category","description"}} 중 보낸 값만 바꾸고 200 PlaceDto.
     * 공개 범위는 받지 않습니다(항상 비공개). 내 장소가 아니거나 id 형식이 틀리면 404 PLACE_NOT_FOUND(장소가 있다는 사실을 숨김).
     */
    @PatchMapping("/places/{placeId}")
    public MyCustomPlaceResponse update(@CurrentUser LoginUser user, @PathVariable String placeId,
            @RequestBody(required = false) UpdateMyPlaceRequest request) {
        long userId = userId(user);
        UpdateMyPlaceRequest body = request == null ? new UpdateMyPlaceRequest(null, null, null) : request;
        return MyCustomPlaceResponse.from(customPlaces.update(new UpdateCustomPlaceCommand(
                userId, publicId(placeId), body.name(), body.category(), body.description())));
    }

    private static UUID publicId(String placeId) {
        try {
            return UUID.fromString(placeId);
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND);
        }
    }

    private static long userId(LoginUser user) {
        if (user == null || user.userId() == null || user.userId() <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return user.userId();
    }
}
