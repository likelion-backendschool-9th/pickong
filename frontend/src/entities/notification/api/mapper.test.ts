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
  plan: null,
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

  it("일정 알림은 한 사람 없이 일정을 싣는다", () => {
    const plan = { id: "5f0c2a8e-1d3b-4c55-9a77-2b6e3f4d5c6a", title: "성수 나들이", date: "2026-12-08" };
    const n = toNotification(dto({ type: "PLAN_REMINDER", actor: null, postId: null, postHasPhoto: false, plan }));
    expect(n?.actor).toBeNull();
    expect(n?.plan).toEqual(plan);
    expect(n?.postImageUrl).toBeNull();
  });

  it("모르는 종류는 목록에서 뺀다", () => {
    const page = toNotificationPage({ items: [dto({ id: "1", type: "PURCHASE" }), dto({ id: "2" })], nextCursor: "2" });
    expect(page.items.map((n) => n.id)).toEqual(["2"]);
    expect(page.nextCursor).toBe("2");
  });
});
