import { describe, expect, it } from "vitest";
import type { Message, ReadPosition } from "./model";
import { advanceRead, unreadBy } from "./readReceipts";

const msg = (id: string, senderId: string, over: Partial<Message> = {}): Message => ({
  id,
  conversationId: "c",
  senderId,
  sender: null,
  isMine: false,
  type: "TEXT",
  text: "t",
  system: null,
  attachment: null,
  createdAt: "",
  ...over,
});

const positions: ReadPosition[] = [
  { userId: "me", lastReadMessageId: "10" },
  { userId: "jimin", lastReadMessageId: "7" },
  { userId: "minsu", lastReadMessageId: null },
];

describe("unreadBy", () => {
  it("보낸 사람은 빼고, 그 메시지보다 앞까지만 읽은 사람 수 (자릿수가 달라도 숫자로 비교)", () => {
    expect(unreadBy(msg("10", "me"), positions)).toBe(2);
    expect(unreadBy(msg("7", "me"), positions)).toBe(1);
    expect(unreadBy(msg("9", "jimin"), positions)).toBe(1);
    expect(unreadBy(msg("6", "me"), [{ userId: "jimin", lastReadMessageId: "10" }])).toBe(0);
  });

  it("보내는 중 · 실패 · 안내 메시지는 세지 않는다", () => {
    expect(unreadBy(msg("pending:x", "me", { status: "sending" }), positions)).toBe(0);
    expect(unreadBy(msg("11", "me", { status: "failed" }), positions)).toBe(0);
    expect(unreadBy(msg("11", "me", { type: "SYSTEM" }), positions)).toBe(0);
  });
});

describe("advanceRead", () => {
  it("앞으로만 옮기고, 그대로면 같은 배열", () => {
    expect(advanceRead(positions, "jimin", "9").find((p) => p.userId === "jimin")?.lastReadMessageId).toBe("9");
    expect(advanceRead(positions, "minsu", "3").find((p) => p.userId === "minsu")?.lastReadMessageId).toBe("3");
    expect(advanceRead(positions, "me", "8")).toBe(positions);
    expect(advanceRead(positions, "stranger", "99")).toBe(positions);
  });
});
