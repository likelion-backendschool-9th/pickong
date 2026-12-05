package com.pickong.notification.application.service;

import com.pickong.notification.application.dto.NewMessagePush;
import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.dto.PushMessage;

/**
 * 푸시 문구 · 이동 경로 (common 5.21). 앱 안 알림 목록의 문구(프론트 notificationText.ts)와 같게 둡니다.
 * 문구가 바뀌면 함께 고칩니다.
 */
final class PushTexts {

    static final String APP_NAME = "찜콩";
    static final String MESSAGE_TYPE = "MESSAGE";
    /** 댓글 · 메시지 본문은 첫 줄을 이만큼까지 (앱 안 알림의 commentText와 같음) */
    static final int PREVIEW_MAX = 100;

    private PushTexts() {
    }

    static PushMessage of(NotificationResult n) {
        String who = n.actor().username();
        String post = n.postId() != null ? "/posts/" + n.postId() : "/users/" + who;
        String comment = n.postId() != null && n.commentId() != null ? post + "?comment=" + n.commentId() : post;
        return switch (n.type()) {
            case FOLLOW -> social(n, who + "님이 회원님을 팔로우했어요.", "/users/" + who);
            case FEED_LIKE -> social(n, who + "님이 회원님의 게시물을 좋아해요.", post);
            case COMMENT -> social(n, withQuote(who + "님이 회원님의 게시물에 댓글을 남겼어요", n.commentText()), comment);
            case COMMENT_REPLY -> social(n, withQuote(who + "님이 회원님의 댓글에 답글을 남겼어요", n.commentText()), comment);
            case COMMENT_LIKE -> social(n, withQuote(who + "님이 회원님의 댓글을 좋아해요", n.commentText()), comment);
        };
    }

    static PushMessage of(NewMessagePush m) {
        String preview = preview(m.text(), m.attachment());
        boolean group = m.groupTitle() != null;
        return new PushMessage(
                group ? m.groupTitle() : m.senderUsername(),
                group ? m.senderUsername() + ": " + preview : preview,
                MESSAGE_TYPE,
                "/messages/" + m.conversationId(),
                "conversation-" + m.conversationId());
    }

    private static PushMessage social(NotificationResult n, String body, String link) {
        return new PushMessage(APP_NAME, body, n.type().name(), link, null);
    }

    /** "…남겼어요: 댓글" — 댓글 본문이 비어 있으면 "…남겼어요." */
    private static String withQuote(String action, String text) {
        String line = firstLine(text);
        return line.isEmpty() ? action + "." : action + ": " + line;
    }

    private static String preview(String text, String attachment) {
        String line = firstLine(text);
        if (!line.isEmpty()) {
            return line;
        }
        if (attachment == null) {
            return "메시지를 보냈어요.";
        }
        return switch (attachment) {
            case "IMAGE" -> "사진을 보냈어요.";
            case "PLACE" -> "장소를 공유했어요.";
            case "POST" -> "게시물을 공유했어요.";
            default -> "메시지를 보냈어요.";
        };
    }

    /** 첫 줄의 앞뒤 공백을 지우고 100자(코드 포인트, 이모지가 잘리지 않게)까지 */
    static String firstLine(String text) {
        if (text == null) {
            return "";
        }
        String line = text.strip().lines().findFirst().orElse("").strip();
        if (line.codePointCount(0, line.length()) <= PREVIEW_MAX) {
            return line;
        }
        return line.substring(0, line.offsetByCodePoints(0, PREVIEW_MAX));
    }
}
