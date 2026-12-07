import { describe, expect, it } from "vitest";
import type { AppNotification } from "@/entities/notification";
import { describeNotification, planDayWord } from "./notificationText";

const POST = "0b6f7c1e-8a52-4c4b-9a43-0d6f2a1b3c4d";

const n = (over: Partial<AppNotification>): AppNotification => ({
  id: "1",
  type: "FOLLOW",
  actor: { id: "a", username: "jimin", nickname: "지민", profileImageUrl: null },
  postId: null,
  commentId: null,
  commentText: null,
  postImageUrl: null,
  plan: null,
  read: false,
  createdAt: "2026-12-02T00:00:00Z",
  ...over,
});

describe("알림 문구 · 이동 경로", () => {
  it("팔로우는 한 사람의 프로필로 간다", () => {
    expect(describeNotification(n({ type: "FOLLOW" }))).toEqual({
      action: "님이 회원님을 팔로우했어요.",
      detail: null,
      href: "/users/jimin",
    });
  });

  it("게시물 좋아요는 게시물로 간다", () => {
    expect(describeNotification(n({ type: "FEED_LIKE", postId: POST })).href).toBe(`/posts/${POST}`);
  });

  it("댓글 · 답글 · 댓글 좋아요는 댓글 첫 줄을 따옴표로 보여 준다", () => {
    const comment = { postId: POST, commentId: "9", commentText: " 좋아요! " };
    expect(describeNotification(n({ type: "COMMENT", ...comment }))).toEqual({
      action: "님이 회원님의 게시물에 댓글을 남겼어요.",
      detail: "“좋아요!”",
      href: `/posts/${POST}?comment=9`,
    });
    expect(describeNotification(n({ type: "COMMENT_REPLY", ...comment })).action).toBe("님이 회원님의 댓글에 답글을 남겼어요.");
    expect(describeNotification(n({ type: "COMMENT_LIKE", ...comment })).action).toBe("님이 회원님의 댓글을 좋아해요.");
  });

  it("댓글 알림은 게시물의 그 댓글로, 댓글 id가 없으면 게시물로 간다", () => {
    const comment = { postId: POST, commentId: "9", commentText: "답글" };
    expect(describeNotification(n({ type: "COMMENT_REPLY", ...comment })).href).toBe(`/posts/${POST}?comment=9`);
    expect(describeNotification(n({ type: "COMMENT_LIKE", ...comment })).href).toBe(`/posts/${POST}?comment=9`);
    expect(describeNotification(n({ type: "COMMENT", postId: POST, commentId: null })).href).toBe(`/posts/${POST}`);
  });

  it("댓글 본문이 비어 있으면 둘째 줄을 보여 주지 않는다", () => {
    expect(describeNotification(n({ type: "COMMENT", postId: POST, commentText: "" })).detail).toBeNull();
  });

  it("일정 알림은 한 사람 없이 한 문장이고, 그 일정으로 간다", () => {
    const plan = { id: "5f0c2a8e-1d3b-4c55-9a77-2b6e3f4d5c6a", title: "성수 나들이", date: "2026-12-08" };
    // 한국 시간 12월 7일 20:00
    expect(describeNotification(n({ type: "PLAN_REMINDER", actor: null, plan, createdAt: "2026-12-07T11:00:00Z" }))).toEqual({
      action: "내일 “성수 나들이” 일정이 있어요.",
      detail: null,
      href: `/plans/${plan.id}`,
    });
  });
});

describe("일정 알림의 날 부르기 (백엔드 PushTexts.dayWord와 같음)", () => {
  it("알림을 만든 한국 날짜 기준으로 오늘 · 내일, 그 밖은 날짜", () => {
    expect(planDayWord("2026-12-08", "2026-12-07T11:00:00Z")).toBe("내일");
    // 한국 시간 12월 8일 08:00 = UTC 12월 7일 23:00
    expect(planDayWord("2026-12-08", "2026-12-07T23:00:00Z")).toBe("오늘");
    expect(planDayWord("2026-12-25", "2026-12-07T11:00:00Z")).toBe("12월 25일");
    // 달이 바뀌는 다음 날
    expect(planDayWord("2027-01-01", "2026-12-31T11:00:00Z")).toBe("내일");
  });
});
