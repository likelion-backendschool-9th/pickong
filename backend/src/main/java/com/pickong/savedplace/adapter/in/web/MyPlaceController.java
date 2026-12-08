package com.pickong.savedplace.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.savedplace.adapter.in.web.request.CreateMyPlaceRequest;
import com.pickong.savedplace.adapter.in.web.response.MyPlaceResponse;
import com.pickong.savedplace.application.dto.CreateMyPlaceCommand;
import com.pickong.savedplace.application.port.in.MyPlaceUseCase;
import com.pickong.savedplace.domain.SavedPlaceErrorCode;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 장소 만들기 (#312) · 삭제 (#508) API. 경로는 /places지만 장소와 내 지도 저장을 함께 다뤄서 savedplace에 둡니다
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

    /**
     * DELETE /api/v1/places/{placeId} — 내가 직접 등록한 장소를 지우고 204 (#508).
     * 내 지도 · 컬렉션에서 빠지고 남겨 둔 사진도 함께 지워집니다. 이 장소를 올린 내 게시물은 장소만 빠진 채 남고,
     * 일정에서는 이 장소가 빠집니다. 남이 가져간 복제본은 남습니다.
     * <ul>
     *   <li>404 PLACE_NOT_FOUND — 남의 장소 · SYSTEM 장소 · 이미 지운 장소 · 없는 id · 형식이 틀린 id (있다는 사실을 숨김)</li>
     * </ul>
     */
    @DeleteMapping("/places/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUser LoginUser user, @PathVariable String placeId) {
        myPlaces.delete(user.userId(), publicId(placeId));
    }

    private static UUID publicId(String placeId) {
        try {
            return UUID.fromString(placeId);
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException(SavedPlaceErrorCode.PLACE_NOT_FOUND);
        }
    }
}
