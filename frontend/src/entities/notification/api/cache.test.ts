import type { InfiniteData } from "@tanstack/react-query";
import { describe, expect, it } from "vitest";
import type { AppNotification, NotificationPage } from "../model";
import { withAllRead, withRead } from "./cache";

const n = (id: string, read = false): AppNotification => ({
  id,
  type: "FOLLOW",
  actor: { id: "a", username: "jimin", nickname: "jimin", profileImageUrl: null },
  postId: null,
  commentId: null,
  commentText: null,
  postImageUrl: null,
  plan: null,
  read,
  createdAt: "2026-12-02T00:00:00Z",
});

const pages = (...items: AppNotification[][]): InfiniteData<NotificationPage, string | undefined> => ({
  pages: items.map((i) => ({ items: i, nextCursor: null })),
  pageParams: items.map(() => undefined),
});

describe("알림 목록 캐시", () => {
  it("하나만 읽음으로 바꾼다", () => {
    const next = withRead(pages([n("3"), n("2")], [n("1")]), "1");
    expect(next?.pages.flatMap((p) => p.items.map((x) => x.read))).toEqual([false, false, true]);
  });

  it("이미 읽었거나 없으면 같은 객체를 돌려준다", () => {
    const data = pages([n("2", true)]);
    expect(withRead(data, "2")).toBe(data);
    expect(withRead(data, "9")).toBe(data);
    expect(withRead(undefined, "1")).toBeUndefined();
  });

  it("모두 읽음으로 바꾼다", () => {
    const next = withAllRead(pages([n("2"), n("1", true)]));
    expect(next?.pages[0].items.every((x) => x.read)).toBe(true);
  });
});
