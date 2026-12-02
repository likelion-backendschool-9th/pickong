import { describe, expect, it } from "vitest";
import type { AppNotification } from "@/entities/notification";
import { describeNotification } from "./notificationText";

const POST = "0b6f7c1e-8a52-4c4b-9a43-0d6f2a1b3c4d";

const n = (over: Partial<AppNotification>): AppNotification => ({
  id: "1",
  type: "FOLLOW",
  actor: { id: "a", username: "jimin", nickname: "지민", profileImageUrl: null },
  postId: null,
  commentId: null,
  commentText: null,
  postImageUrl: null,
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
});
