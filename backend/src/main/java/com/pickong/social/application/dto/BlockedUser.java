package com.pickong.social.application.dto;

import java.time.OffsetDateTime;

/**
 * 내가 차단한 회원 한 명 (차단 목록 화면용)
 *
 * @param blockId     차단 행 id. 다음 페이지 cursor로 씀
 * @param publicId    회원 공개 id (users.public_id). 내부 순번 id는 내보내지 않음
 * @param displayName 표시 이름. 없으면 null (응답에서 아이디로 대신함)
 */
public record BlockedUser(
        long blockId,
        String publicId,
        String username,
        String displayName,
        String profileImageUrl,
        OffsetDateTime blockedAt) {
}
