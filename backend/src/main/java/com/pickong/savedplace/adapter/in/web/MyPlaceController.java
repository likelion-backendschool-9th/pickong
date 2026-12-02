package com.pickong.savedplace.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.savedplace.adapter.in.web.request.CreateMyPlaceRequest;
import com.pickong.savedplace.adapter.in.web.response.MyPlaceResponse;
import com.pickong.savedplace.application.dto.CreateMyPlaceCommand;
import com.pickong.savedplace.application.port.in.MyPlaceUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 장소 만들기 API (#312). 경로는 /places지만 장소 생성과 내 지도 저장을 함께 해서 savedplace에 둡니다
 * (회원 장소 상세 GET /places/{placeId}와 같은 이유, backend_blueprint savedplace).
 * 로그인과 CSRF 헤더가 필요합니다.
 */
@RestController
public class MyPlaceController {

    private final MyPlaceUseCase myPlaces;

    public MyPlaceController(MyPlaceUseCase myPlaces) {
        this.myPlaces = myPlaces;
    }

    /**
     * POST /api/v1/places — 지도에서 지정한 위치에 내 장소를 만들고 내 지도에 저장, 201.
     * 내 장소는 항상 비공개입니다(공개 지도에 올리는 길은 제보). 응답은 PlaceDto + savedPlaceId.
     * <ul>
     *   <li>400 SUBMISSION_NAME_REQUIRED · NAME_TOO_LONG — 이름이 없거나 40자 초과</li>
     *   <li>400 CATEGORY_REQUIRED · INVALID_CATEGORY — 카테고리가 없거나 모르는 값</li>
     *   <li>400 DESCRIPTION_TOO_LONG — 설명 200자 초과</li>
     *   <li>400 INVALID_COORDINATES — 좌표가 없거나 범위 밖</li>
     * </ul>
     */
    @PostMapping("/places")
    @ResponseStatus(HttpStatus.CREATED)
    public MyPlaceResponse create(@CurrentUser LoginUser user, @RequestBody CreateMyPlaceRequest request) {
        return MyPlaceResponse.from(myPlaces.create(new CreateMyPlaceCommand(
                user.userId(), request.name(), request.category(), request.description(), request.lat(), request.lng())));
    }
}
