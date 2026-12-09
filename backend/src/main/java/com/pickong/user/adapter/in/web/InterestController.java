package com.pickong.user.adapter.in.web;

import com.pickong.user.adapter.in.web.response.InterestCatalogResponse;
import com.pickong.user.application.port.in.UserInterestUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관심사 목록 API (#595). 가입 화면이 로그인 전에 불러서 공개 경로임 (SecurityConfig) */
@RestController
@RequestMapping("/interests")
public class InterestController {

    private final UserInterestUseCase userInterestUseCase;

    public InterestController(UserInterestUseCase userInterestUseCase) {
        this.userInterestUseCase = userInterestUseCase;
    }

    /** GET /api/v1/interests — 묶음 순서대로 태그 · 개수 규칙 */
    @GetMapping
    public InterestCatalogResponse catalog() {
        return new InterestCatalogResponse(userInterestUseCase.catalog());
    }
}
