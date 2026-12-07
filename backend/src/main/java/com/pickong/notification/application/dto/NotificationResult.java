package com.pickong.notification.application.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 목록의 한 줄. 문구 · 이동 경로는 프론트가 type과 대상으로 만듭니다.
 *
 * @param actor        그 일을 한 회원. 일정 알림처럼 한 사람이 없으면 null
 * @param postId       대상 게시물 공개 id (댓글이면 그 댓글의 게시물). 게시물 알림이 아니면 null
 * @param commentId    대상 댓글 id (COMMENT · COMMENT_REPLY는 새 댓글, COMMENT_LIKE는 내 댓글). 아니면 null
 * @param commentText  대상 댓글 본문 첫 줄(100자까지). 댓글이 아니면 null
 * @param postHasPhoto 대상 게시물에 확인이 끝난 사진이 있는지 (대표 사진 /feeds/{id}/cover를 보여 줄지)
 * @param plan         대상 일정 (PLAN_REMINDER). 아니면 null
 */
public record NotificationResult(
        long id,
        NotificationType type,
        Actor actor,
        UUID postId,
        Long commentId,
        String commentText,
        boolean postHasPhoto,
        Plan plan,
        boolean read,
        OffsetDateTime createdAt) {

    /** 그 일을 한 회원. name은 이름(없으면 null) */
    public record Actor(UUID publicId, String username, String name, String profileImageUrl) {
    }

    /** 대상 일정. date는 방문할 날 */
    public record Plan(UUID publicId, String title, LocalDate date) {
    }
}
