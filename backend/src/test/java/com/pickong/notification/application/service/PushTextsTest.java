package com.pickong.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.notification.application.dto.NewMessagePush;
import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.dto.NotificationType;
import com.pickong.notification.application.dto.PushMessage;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 푸시 문구 · 이동 경로 (common 5.21 '내용') */
class PushTextsTest {

    private static final UUID POST = UUID.fromString("00000000-0000-0000-0000-000000000077");

    @Test
    @DisplayName("팔로우 · 게시물 좋아요: 제목은 찜콩, 누르면 프로필 · 게시물")
    void social() {
        assertThat(PushTexts.of(n(NotificationType.FOLLOW, null, null, null))).isEqualTo(new PushMessage(
                "찜콩", "jimin님이 회원님을 팔로우했어요.", "FOLLOW", "/users/jimin", null));
        assertThat(PushTexts.of(n(NotificationType.FEED_LIKE, POST, null, null))).isEqualTo(new PushMessage(
                "찜콩", "jimin님이 회원님의 게시물을 좋아해요.", "FEED_LIKE", "/posts/" + POST, null));
    }

    @Test
    @DisplayName("댓글 · 답글 · 댓글 좋아요: 댓글 첫 줄을 붙이고, 누르면 그 댓글로")
    void comments() {
        String link = "/posts/" + POST + "?comment=9";
        assertThat(PushTexts.of(n(NotificationType.COMMENT, POST, 9L, "맛있어 보여요"))).isEqualTo(new PushMessage(
                "찜콩", "jimin님이 회원님의 게시물에 댓글을 남겼어요: 맛있어 보여요", "COMMENT", link, null));
        assertThat(PushTexts.of(n(NotificationType.COMMENT_REPLY, POST, 9L, "저도요")).body())
                .isEqualTo("jimin님이 회원님의 댓글에 답글을 남겼어요: 저도요");
        assertThat(PushTexts.of(n(NotificationType.COMMENT_LIKE, POST, 9L, "내 댓글")).body())
                .isEqualTo("jimin님이 회원님의 댓글을 좋아해요: 내 댓글");
    }

    @Test
    @DisplayName("댓글 본문이 비어 있으면 인용 없이 마침표로 끝냄")
    void emptyComment() {
        assertThat(PushTexts.of(n(NotificationType.COMMENT, POST, 9L, "  ")).body())
                .isEqualTo("jimin님이 회원님의 게시물에 댓글을 남겼어요.");
    }

    @Test
    @DisplayName("메시지 1:1: 제목은 보낸 사람, 본문은 첫 줄. 같은 대화방은 tag로 겹침")
    void direct() {
        assertThat(PushTexts.of(message(null, "안녕\n두 번째 줄", null))).isEqualTo(new PushMessage(
                "minsu", "안녕", "MESSAGE", "/messages/5", "conversation-5"));
    }

    @Test
    @DisplayName("메시지 그룹: 제목은 그룹 이름, 본문은 '보낸 사람: 내용'")
    void group() {
        PushMessage m = PushTexts.of(message("주말 모임", "어디서 볼까", null));
        assertThat(m.title()).isEqualTo("주말 모임");
        assertThat(m.body()).isEqualTo("minsu: 어디서 볼까");
    }

    @Test
    @DisplayName("첨부만 보낸 메시지는 첨부 종류로 문구를 만듦")
    void attachments() {
        assertThat(PushTexts.of(message(null, null, "IMAGE")).body()).isEqualTo("사진을 보냈어요.");
        assertThat(PushTexts.of(message(null, "", "PLACE")).body()).isEqualTo("장소를 공유했어요.");
        assertThat(PushTexts.of(message("모임", null, "POST")).body()).isEqualTo("minsu: 게시물을 공유했어요.");
    }

    @Test
    @DisplayName("첫 줄은 앞뒤 공백을 지우고 100자(코드 포인트)까지 — 이모지를 반으로 자르지 않음")
    void firstLine() {
        assertThat(PushTexts.firstLine("\n  첫 줄  \n둘째")).isEqualTo("첫 줄");
        String emoji = "😀".repeat(120);
        String cut = PushTexts.firstLine(emoji);
        assertThat(cut.codePointCount(0, cut.length())).isEqualTo(100);
        assertThat(cut).isEqualTo("😀".repeat(100));
        assertThat(PushTexts.firstLine(null)).isEmpty();
    }

    @Test
    @DisplayName("일정 알림: 알림을 만든 날(한국 시간) 기준 '내일' · '오늘', 누르면 그 일정 (#479)")
    void planReminder() {
        UUID plan = UUID.fromString("00000000-0000-0000-0000-000000000088");
        // 한국 시간 12월 7일 20:00 = UTC 11:00
        OffsetDateTime evening = OffsetDateTime.parse("2026-12-07T11:00:00Z");
        assertThat(PushTexts.of(planN(plan, LocalDate.of(2026, 12, 8), evening))).isEqualTo(new PushMessage(
                "찜콩", "내일 “성수 나들이” 일정이 있어요.", "PLAN_REMINDER", "/plans/" + plan, null));
        // 한국 시간 12월 8일 08:00 = UTC 12월 7일 23:00 — UTC 날짜로 세면 '내일'이 되므로 한국 날짜로 셈
        OffsetDateTime morning = OffsetDateTime.parse("2026-12-07T23:00:00Z");
        assertThat(PushTexts.of(planN(plan, LocalDate.of(2026, 12, 8), morning)).body())
                .isEqualTo("오늘 “성수 나들이” 일정이 있어요.");
    }

    @Test
    @DisplayName("일정 알림: 오늘 · 내일이 아니면 날짜로")
    void planReminderOtherDay() {
        assertThat(PushTexts.dayWord(LocalDate.of(2026, 12, 25), OffsetDateTime.parse("2026-12-07T11:00:00Z")))
                .isEqualTo("12월 25일");
    }

    private static NotificationResult planN(UUID planId, LocalDate date, OffsetDateTime createdAt) {
        return new NotificationResult(1L, NotificationType.PLAN_REMINDER, null, null, null, null, false,
                new NotificationResult.Plan(planId, "성수 나들이", date), false, createdAt);
    }

    private static NotificationResult n(NotificationType type, UUID postId, Long commentId, String commentText) {
        return new NotificationResult(1L, type, new NotificationResult.Actor(UUID.randomUUID(), "jimin", "지민", null),
                postId, commentId, commentText, false, null, false, OffsetDateTime.now());
    }

    private static NewMessagePush message(String groupTitle, String text, String attachment) {
        return new NewMessagePush(5L, groupTitle, "minsu", text, attachment, List.of(2L));
    }
}
