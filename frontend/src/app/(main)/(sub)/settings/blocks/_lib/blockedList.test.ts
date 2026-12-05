import { describe, expect, it } from "vitest";
import { withoutBlockedUser, type BlockedUserPage } from "./blockedList";

const user = (id: string) => ({ id, username: `user_${id}`, profileImageUrl: null, blockedAt: "2026-12-01T00:00:00Z" });

describe("withoutBlockedUser", () => {
  const pages: BlockedUserPage[] = [
    { users: [user("a"), user("b")], nextCursor: 10 },
    { users: [user("c")], nextCursor: null },
  ];

  it("해제한 회원만 빼고 나머지 순서와 페이지 cursor는 그대로", () => {
    expect(withoutBlockedUser(pages, "b")).toEqual([
      { users: [user("a")], nextCursor: 10 },
      { users: [user("c")], nextCursor: null },
    ]);
  });

  it("뒤 페이지에 있는 회원도 뺌", () => {
    expect(withoutBlockedUser(pages, "c")[1].users).toEqual([]);
  });

  it("목록에 없는 회원이면 내용이 같음 (다른 기기에서 이미 빠진 경우)", () => {
    expect(withoutBlockedUser(pages, "zzz")).toEqual(pages);
  });

  it("원래 페이지 배열은 바꾸지 않음", () => {
    withoutBlockedUser(pages, "a");
    expect(pages[0].users).toHaveLength(2);
  });
});
