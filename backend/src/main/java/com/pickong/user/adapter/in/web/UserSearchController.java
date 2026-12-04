package com.pickong.user.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.user.adapter.in.web.response.UserSearchResponse;
import com.pickong.user.application.port.in.UserSearchUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 통합 검색 중 사용자 (common 5.20, #367).
 * {@code GET /search}는 경로가 하나지만 {@code type}마다 대상을 소유한 모듈이 받습니다(blueprint 3장 '통합 검색 · 장소 검색').
 * {@code type}이 없거나 맞는 컨트롤러가 없으면 GlobalExceptionHandler가 400 INVALID_INPUT으로 바꿉니다.
 */
@RestController
public class UserSearchController {

    private final UserSearchUseCase userSearchUseCase;

    public UserSearchController(UserSearchUseCase userSearchUseCase) {
        this.userSearchUseCase = userSearchUseCase;
    }

    /** GET /api/v1/search?q=&type=user — 아이디로 회원 찾기. 로그인 필수, 최대 50명. q가 없거나 비면 빈 목록 */
    @GetMapping(path = "/search", params = "type=user")
    public UserSearchResponse search(@CurrentUser LoginUser viewer, @RequestParam(required = false) String q) {
        return UserSearchResponse.from(userSearchUseCase.search(viewer.userId(), q));
    }
}
