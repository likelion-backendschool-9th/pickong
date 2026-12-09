package com.pickong.user.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.user.adapter.in.web.request.UpdateInterestsRequest;
import com.pickong.user.adapter.in.web.response.InterestsResponse;
import com.pickong.user.application.port.in.UserInterestUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 내 관심사 API (#595, 프로필 편집). 로그인이 필요하고 PUT은 CSRF 헤더가 필요함 */
@RestController
@RequestMapping("/me/interests")
public class MyInterestController {

    private final UserInterestUseCase userInterestUseCase;

    public MyInterestController(UserInterestUseCase userInterestUseCase) {
        this.userInterestUseCase = userInterestUseCase;
    }

    /** GET /api/v1/me/interests — 내 관심사. 고른 적 없는 기존 회원은 [] */
    @GetMapping
    public InterestsResponse get(@CurrentUser LoginUser user) {
        return new InterestsResponse(userInterestUseCase.getInterests(user.userId()));
    }

    /** PUT /api/v1/me/interests — 보낸 목록으로 통째로 바꿈. 규칙에 안 맞으면 400 INVALID_INTEREST · INTEREST_COUNT_OUT_OF_RANGE */
    @PutMapping
    public InterestsResponse replace(@CurrentUser LoginUser user, @RequestBody UpdateInterestsRequest request) {
        return new InterestsResponse(userInterestUseCase.replaceInterests(user.userId(), request.interests()));
    }
}
