package com.pickong.social.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.social.adapter.in.web.response.FollowUserResponse;
import com.pickong.social.application.port.in.FollowListQueryUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 프로필의 팔로워 · 팔로잉 목록 (#358). 로그인이 필요합니다(프로필과 같음).
 * 최근 팔로우순이고 페이지를 나누지 않습니다. 화면이 받은 목록 안에서 아이디 · 이름으로 찾습니다.
 */
@RestController
public class FollowListController {

    private final FollowListQueryUseCase followListQueryUseCase;

    public FollowListController(FollowListQueryUseCase followListQueryUseCase) {
        this.followListQueryUseCase = followListQueryUseCase;
    }

    /**
     * GET /api/v1/users/{username}/followers — username을 팔로우하는 사람들. 프론트 UserDto 배열
     * <ul>
     *   <li>404 USER_NOT_FOUND — 없음 · 정상 회원이 아님 · 상대만 나를 차단함</li>
     *   <li>내가 차단한 회원이면 빈 목록. 정상이 아닌 회원 · 나와 차단 사이인 회원은 목록에서 빠짐</li>
     * </ul>
     */
    @GetMapping("/users/{username}/followers")
    public List<FollowUserResponse> followers(@CurrentUser LoginUser viewer, @PathVariable String username) {
        return followListQueryUseCase.followersOf(viewer.userId(), username).stream().map(FollowUserResponse::from).toList();
    }

    /** GET /api/v1/users/{username}/following — username이 팔로우하는 사람들. 규칙은 followers와 같습니다 */
    @GetMapping("/users/{username}/following")
    public List<FollowUserResponse> following(@CurrentUser LoginUser viewer, @PathVariable String username) {
        return followListQueryUseCase.followingOf(viewer.userId(), username).stream().map(FollowUserResponse::from).toList();
    }
}
