import { QueryClient } from "@tanstack/react-query";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { Conversation, MessageThread } from "../model";
import { unreadBy } from "../readReceipts";
import type { MessageDto } from "./dto";
import { conversationKeys } from "./keys";

// 실제 연결 없이 이벤트 → 캐시 반영만 확인합니다.
vi.mock("@/shared/realtime/connection", () => ({ realtime: {} }));

const { handleEvent } = await import("./realtime");

const ROOM = "1";

const conversation = (readPositions: Conversation["readPositions"]): Conversation => ({
  id: ROOM,
  type: "GROUP",
  title: "모임",
  imageUrl: null,
  partner: null,
  members: [],
  memberCount: readPositions.length,
  lastMessage: null,
  unreadCount: 0,
  readPositions,
  muted: false,
  blockedByMe: false,
  createdAt: "2026-11-29T00:00:00Z",
  updatedAt: "2026-11-29T00:00:00Z",
});

const messageDto = (id: string, senderId: string, over: Partial<MessageDto> = {}): MessageDto => ({
  id,
  conversationId: ROOM,
  senderId,
  sender: null,
  isMine: senderId === "me",
  type: "TEXT",
  text: "안녕",
  system: null,
  attachment: null,
  createdAt: "2026-11-29T00:00:01Z",
  ...over,
});

const positionsOf = (qc: QueryClient, id = ROOM) =>
  qc.getQueryData<Conversation>(conversationKeys.detail(id))?.readPositions;

describe("실시간 이벤트 → 대화방 상세의 읽음 위치", () => {
  let qc: QueryClient;

  beforeEach(() => {
    qc = new QueryClient();
    qc.setQueryData(conversationKeys.messages(ROOM), { items: [], olderCursor: null });
    qc.setQueryData(
      conversationKeys.detail(ROOM),
      conversation([
        { userId: "me", lastReadMessageId: "10" },
        { userId: "jimin", lastReadMessageId: "10" },
        { userId: "minsu", lastReadMessageId: null },
      ]),
    );
  });

  it("새 메시지: 보낸 사람의 위치만 그 메시지로 옮겨, 그 메시지의 숫자는 보낸 사람을 뺀 안 읽은 사람 수", () => {
    handleEvent(qc, { type: "MESSAGE_CREATED", data: messageDto("11", "jimin") });

    expect(positionsOf(qc)).toEqual([
      { userId: "me", lastReadMessageId: "10" },
      { userId: "jimin", lastReadMessageId: "11" },
      { userId: "minsu", lastReadMessageId: null },
    ]);
    const thread = qc.getQueryData<MessageThread>(conversationKeys.messages(ROOM))!;
    expect(thread.items.map((m) => m.id)).toEqual(["11"]);
    expect(unreadBy(thread.items[0], positionsOf(qc)!)).toBe(2);
  });

  it("안내 메시지는 읽음 위치를 옮기지 않음", () => {
    const before = positionsOf(qc);
    handleEvent(qc, {
      type: "MESSAGE_CREATED",
      data: messageDto("11", "jimin", {
        type: "SYSTEM",
        text: null,
        system: { event: "INVITED", actor: { id: "jimin", username: "jimin" }, targets: [], title: null },
      }),
    });
    expect(positionsOf(qc)).toBe(before);
  });

  it("READ_UPDATED: 읽은 사람의 위치를 앞으로 옮기고, 뒤로는 옮기지 않음", () => {
    handleEvent(qc, { type: "READ_UPDATED", data: { conversationId: ROOM, userId: "minsu", lastReadMessageId: "9" } });
    expect(positionsOf(qc)?.find((p) => p.userId === "minsu")?.lastReadMessageId).toBe("9");

    handleEvent(qc, { type: "READ_UPDATED", data: { conversationId: ROOM, userId: "jimin", lastReadMessageId: "8" } });
    expect(positionsOf(qc)?.find((p) => p.userId === "jimin")?.lastReadMessageId).toBe("10");
  });

  it("상세를 열지 않은 대화방의 이벤트는 상세 캐시를 만들지 않음", () => {
    handleEvent(qc, { type: "READ_UPDATED", data: { conversationId: "2", userId: "jimin", lastReadMessageId: "20" } });
    handleEvent(qc, { type: "MESSAGE_CREATED", data: messageDto("21", "jimin", { conversationId: "2" }) });
    expect(qc.getQueryData(conversationKeys.detail("2"))).toBeUndefined();
    expect(positionsOf(qc)?.find((p) => p.userId === "jimin")?.lastReadMessageId).toBe("10");
  });
});
