package com.pickong.social.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.social.adapter.in.web.response.BlockedUserPageResponse;
import com.pickong.social.application.port.in.RelationCommandUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 차단 · 해제 · 내 차단 목록 (#179). 로그인 필수
 * 차단하는 사람은 요청 값이 아니라 로그인 사용자로 정함 (요청으로 받으면 남의 계정으로 차단시킬 수 있음)
 */
@Validated
@RestController
public class BlockController {

    private final RelationCommandUseCase relationCommandUseCase;
    private final RelationQueryUseCase relationQueryUseCase;

    public BlockController(RelationCommandUseCase relationCommandUseCase, RelationQueryUseCase relationQueryUseCase) {
        this.relationCommandUseCase = relationCommandUseCase;
        this.relationQueryUseCase = relationQueryUseCase;
    }

    // 차단 — 201 Created. 자기 자신 400, 이미 차단 409, 없는 회원 404. 서로의 팔로우도 함께 끊김
    @PostMapping("/users/{username}/block")
    @ResponseStatus(HttpStatus.CREATED)
    public void block(@PathVariable String username, @CurrentUser LoginUser user) {
        relationCommandUseCase.block(user.userId(), username);
    }

    // 차단 해제 — 204 No Content. 차단 관계가 없으면 404
    @DeleteMapping("/users/{username}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@PathVariable String username, @CurrentUser LoginUser user) {
        relationCommandUseCase.unblock(user.userId(), username);
    }

    // 내 차단 목록 — 최근 차단순. limit 1~50 필수, cursor는 이전 페이지의 nextCursor
    @GetMapping("/me/blocks")
    public BlockedUserPageResponse myBlocks(
            @CurrentUser LoginUser user,
            @RequestParam(required = false) @Positive(message = "cursor는 양수여야 합니다") Long cursor,
            @RequestParam @Min(value = 1, message = "limit은 1 이상이어야 합니다") @Max(value = 50, message = "limit은 50 이하이어야 합니다") int limit) {
        return BlockedUserPageResponse.from(relationQueryUseCase.myBlocks(user.userId(), cursor, limit));
    }
}
