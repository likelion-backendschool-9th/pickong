package com.pickong.notification.adapter.in.web.response;

import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.dto.NotificationType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 한 줄 (#319). ID는 문자열(common 5.4). 문구 · 이동 경로는 프론트가 type으로 만듭니다.
 *
 * @param actor        그 일을 한 회원 (프론트 UserSummaryDto. nickname은 이름, 없으면 아이디). 일정 알림은 null
 * @param postId       대상 게시물 공개 id (FEED_LIKE · COMMENT · COMMENT_REPLY · COMMENT_LIKE). 아니면 null
 * @param commentId    대상 댓글 id (COMMENT · COMMENT_REPLY는 새 댓글, COMMENT_LIKE는 내 댓글). 아니면 null
 * @param commentText  대상 댓글 첫 줄(100자까지). 댓글이 아니면 null
 * @param postHasPhoto 대상 게시물 대표 사진(/feeds/{postId}/cover)을 보여 줄 수 있는지
 * @param plan         대상 일정 (PLAN_REMINDER, #479). 아니면 null
 */
public record NotificationResponse(
        String id,
        NotificationType type,
        Actor actor,
        UUID postId,
        String commentId,
        String commentText,
        boolean postHasPhoto,
        Plan plan,
        boolean read,
        OffsetDateTime createdAt) {

    public record Actor(UUID id, String username, String nickname, String profileImageUrl) {
    }

    /** id는 일정 공개 id, date는 방문할 날(YYYY-MM-DD) */
    public record Plan(UUID id, String title, LocalDate date) {
    }

    public static NotificationResponse from(NotificationResult r) {
        NotificationResult.Actor a = r.actor();
        Actor actor = a == null ? null
                : new Actor(a.publicId(), a.username(), a.name() != null ? a.name() : a.username(), a.profileImageUrl());
        NotificationResult.Plan p = r.plan();
        Plan plan = p == null ? null : new Plan(p.publicId(), p.title(), p.date());
        return new NotificationResponse(String.valueOf(r.id()), r.type(), actor,
                r.postId(), r.commentId() == null ? null : String.valueOf(r.commentId()), r.commentText(),
                r.postHasPhoto(), plan, r.read(), r.createdAt());
    }
}
