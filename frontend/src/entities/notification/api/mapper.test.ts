import { describe, expect, it } from "vitest";
import type { NotificationDto } from "./dto";
import { toNotification, toNotificationPage } from "./mapper";

const dto = (over: Partial<NotificationDto> = {}): NotificationDto => ({
  id: "7",
  type: "FEED_LIKE",
  actor: { id: "a-1", username: "jimin", nickname: "지민", profileImageUrl: null },
  postId: "0b6f7c1e-8a52-4c4b-9a43-0d6f2a1b3c4d",
  commentId: null,
  commentText: null,
  postHasPhoto: true,
  read: false,
  createdAt: "2026-12-02T00:00:00Z",
  ...over,
});

describe("알림 DTO → 모델", () => {
  it("사진이 있는 게시물이면 대표 사진 주소를 만든다", () => {
    expect(toNotification(dto())?.postImageUrl).toBe("/api/v1/feeds/0b6f7c1e-8a52-4c4b-9a43-0d6f2a1b3c4d/cover");
  });

  it("사진이 없거나 게시물이 없으면 대표 사진이 없다", () => {
    expect(toNotification(dto({ postHasPhoto: false }))?.postImageUrl).toBeNull();
    expect(toNotification(dto({ type: "FOLLOW", postId: null, postHasPhoto: false }))?.postImageUrl).toBeNull();
  });

  it("모르는 종류는 목록에서 뺀다", () => {
    const page = toNotificationPage({ items: [dto({ id: "1", type: "PLAN_REMINDER" }), dto({ id: "2" })], nextCursor: "2" });
    expect(page.items.map((n) => n.id)).toEqual(["2"]);
    expect(page.nextCursor).toBe("2");
  });
});
