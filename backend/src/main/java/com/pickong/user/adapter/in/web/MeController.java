package com.pickong.user.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.user.adapter.in.web.request.ChangeProfileImageRequest;
import com.pickong.user.adapter.in.web.request.DefaultVisibilityRequest;
import com.pickong.user.adapter.in.web.request.MapSettingsRequest;
import com.pickong.user.adapter.in.web.request.UpdateMeRequest;
import com.pickong.user.adapter.in.web.response.DefaultVisibilityResponse;
import com.pickong.user.adapter.in.web.response.MapSettingsResponse;
import com.pickong.user.adapter.in.web.response.MeResponse;
import com.pickong.user.application.port.in.UserCommandUseCase;
import com.pickong.user.application.port.in.UserQueryUseCase;
import com.pickong.user.application.port.in.UserSettingsUseCase;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 내 정보 API. 로그인이 필요하고, PATCH · PUT · DELETE는 CSRF 헤더(X-XSRF-TOKEN)가 필요합니다. */
@RestController
@RequestMapping("/me")
public class MeController {

    private final UserQueryUseCase userQueryUseCase;
    private final UserCommandUseCase userCommandUseCase;
    private final UserSettingsUseCase userSettingsUseCase;

    public MeController(UserQueryUseCase userQueryUseCase, UserCommandUseCase userCommandUseCase,
                        UserSettingsUseCase userSettingsUseCase) {
        this.userQueryUseCase = userQueryUseCase;
        this.userCommandUseCase = userCommandUseCase;
        this.userSettingsUseCase = userSettingsUseCase;
    }

    /** GET /api/v1/me — 내 정보 */
    @GetMapping
    public MeResponse me(@CurrentUser LoginUser user) {
        return MeResponse.from(userQueryUseCase.getMe(user.userId()));
    }

    /**
     * PATCH /api/v1/me — 보낸 항목만 바꾸고 바뀐 내 정보를 돌려줍니다.
     * <ul>
     *   <li>400 INVALID_USERNAME · INVALID_NAME · INVALID_BIO · INVALID_REGION</li>
     *   <li>409 USERNAME_TAKEN — 사용 중 · 예약어</li>
     *   <li>409 USERNAME_CHANGE_TOO_SOON — 마지막 아이디 변경 후 14일 이내</li>
     * </ul>
     * 아이디를 바꿔도 로그인은 유지됩니다(토큰에는 아이디가 아니라 회원 번호가 들어 있음).
     */
    @PatchMapping
    public MeResponse update(@CurrentUser LoginUser user, @RequestBody UpdateMeRequest request) {
        return MeResponse.from(userCommandUseCase.updateProfile(user.userId(), request.toCommand()));
    }

    /**
     * PUT /api/v1/me/profile-image — 프로필 사진 바꾸기 (#459). 본문 {@code {"mediaId":"123"}}, 바뀐 내 정보를 돌려줍니다.
     * 흐름: POST /media/presigned(purpose PROFILE_IMAGE) → 저장소 PUT → POST /media/{id}/confirm → 이 API
     * <ul>
     *   <li>400 INVALID_INPUT — mediaId가 없거나 양의 정수가 아님</li>
     *   <li>404 MEDIA_NOT_FOUND — 없거나 남의 사진</li>
     *   <li>400 MEDIA_NOT_UPLOADED — 업로드 확인 전 · MEDIA_PURPOSE_MISMATCH — 프로필 사진이 아님</li>
     *   <li>409 MEDIA_UPLOAD_FAILED — 실패한 사진</li>
     * </ul>
     */
    @PutMapping("/profile-image")
    public MeResponse changeProfileImage(@CurrentUser LoginUser user, @Valid @RequestBody ChangeProfileImageRequest request) {
        return MeResponse.from(userCommandUseCase.changeProfileImage(user.userId(), request.mediaIdValue()));
    }

    /** DELETE /api/v1/me/profile-image — 기본 이미지로 되돌리고 바뀐 내 정보를 돌려줍니다 (#459). 원래 없어도 200 */
    @DeleteMapping("/profile-image")
    public MeResponse removeProfileImage(@CurrentUser LoginUser user) {
        return MeResponse.from(userCommandUseCase.changeProfileImage(user.userId(), null));
    }

    /**
     * GET /api/v1/me/map-settings — 내 지도 설정 {@code {"mapScope":"MINE_AND_FEED"}} (#300).
     * 지도탭에 그릴 핀의 범위: MINE_AND_FEED(내 장소 + 게시물 장소, 저장한 적이 없을 때 기본) · ALL(+ SYSTEM 장소) · MINE_ONLY(내 장소만)
     */
    @GetMapping("/map-settings")
    public MapSettingsResponse mapSettings(@CurrentUser LoginUser user) {
        return MapSettingsResponse.from(userSettingsUseCase.getMapSettings(user.userId()));
    }

    /**
     * PATCH /api/v1/me/map-settings — 지도 표시 범위를 바꾸고 저장한 값을 돌려줍니다. 본문 {@code {"mapScope":"ALL"}}.
     * 값이 빠졌거나 MINE_AND_FEED · ALL · MINE_ONLY가 아니면 400 INVALID_INPUT
     */
    @PatchMapping("/map-settings")
    public MapSettingsResponse updateMapSettings(@CurrentUser LoginUser user, @RequestBody MapSettingsRequest request) {
        return MapSettingsResponse.from(userSettingsUseCase.updateMapSettings(user.userId(), request.toSettings()));
    }

    /**
     * GET /api/v1/me/default-visibility — 새 게시물 · 컬렉션의 기본 공개 범위 {@code {"post":"PUBLIC","collection":"PRIVATE"}} (#482).
     * 저장한 적이 없으면 게시물 = PUBLIC, 컬렉션 = PRIVATE
     */
    @GetMapping("/default-visibility")
    public DefaultVisibilityResponse defaultVisibility(@CurrentUser LoginUser user) {
        return DefaultVisibilityResponse.from(userSettingsUseCase.getDefaultVisibility(user.userId()));
    }

    /**
     * PUT /api/v1/me/default-visibility — 두 값을 모두 받아 바꾸고 저장한 값을 돌려줍니다.
     * 값이 빠졌거나 PUBLIC · FOLLOWERS · PRIVATE가 아니면 400 INVALID_INPUT
     */
    @PutMapping("/default-visibility")
    public DefaultVisibilityResponse updateDefaultVisibility(@CurrentUser LoginUser user,
                                                             @RequestBody DefaultVisibilityRequest request) {
        return DefaultVisibilityResponse.from(
                userSettingsUseCase.updateDefaultVisibility(user.userId(), request.toDefaultVisibility()));
    }
}
