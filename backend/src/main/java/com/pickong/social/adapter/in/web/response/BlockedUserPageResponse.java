package com.pickong.social.adapter.in.web.response;

import com.pickong.social.application.dto.BlockedUser;
import com.pickong.social.application.dto.BlockedUserPage;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * GET /me/blocks 응답. 게시물 목록(FeedPageResponse)과 같은 커서 페이지 모양
 *
 * @param nextCursor 다음 페이지를 부를 때 cursor로 넘길 값. 더 없으면 null
 */
public record BlockedUserPageResponse(List<BlockedUserResponse> users, Long nextCursor, boolean hasNext) {

    /**
     * 차단한 회원 한 명. 내부 순번 id는 내보내지 않고 공개 id(users.public_id)만 내보냄
     *
     * @param nickname 표시 이름. 없으면 아이디 (게시물 작성자 요약과 같은 규칙)
     */
    public record BlockedUserResponse(
            String id,
            String username,
            String nickname,
            String profileImageUrl,
            OffsetDateTime blockedAt) {

        static BlockedUserResponse from(BlockedUser user) {
            String nickname = user.displayName() == null || user.displayName().isBlank()
                    ? user.username() : user.displayName();
            return new BlockedUserResponse(user.publicId(), user.username(), nickname, user.profileImageUrl(),
                    user.blockedAt());
        }
    }

    public static BlockedUserPageResponse from(BlockedUserPage page) {
        return new BlockedUserPageResponse(
                page.users().stream().map(BlockedUserResponse::from).toList(), page.nextCursor(), page.hasNext());
    }
}
