import { QueryClient } from "@tanstack/react-query";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/shared/api/errors";
import type { MessageThread } from "../model";
import type { MessageDto } from "./dto";
import { conversationKeys } from "./keys";

// 실제 연결 · 업로드 · canvas 없이 보내기 흐름(보내는 중 말풍선 → 사진 준비 · 업로드 → STOMP 보내기 → 확정)만 확인합니다.
const realtime = vi.hoisted(() => ({
  connected: true,
  published: [] as { destination: string; body: Record<string, unknown> }[],
  acquire: () => () => {},
  whenConnected: () => (realtime.connected ? Promise.resolve() : Promise.reject(new Error("closed"))),
  publish: (destination: string, body: Record<string, unknown>) => {
    if (!realtime.connected) return false;
    realtime.published.push({ destination, body });
    return true;
  },
}));
vi.mock("@/shared/realtime/connection", () => ({ realtime }));

// 업로드는 화면이 넘기는 함수 (엔티티는 media를 import하지 않음)
const uploadImage = vi.fn<(file: Blob) => Promise<number>>();
const prepareImage = vi.hoisted(() => vi.fn(async (file: Blob) => file));
vi.mock("@/shared/lib/image", () => ({ prepareImage }));

const { handleEvent, photoToRetry, sendMessage } = await import("./realtime");

const ROOM = "1";
const file = new Blob(["photo"], { type: "image/jpeg" });

const thread = (qc: QueryClient) => qc.getQueryData<MessageThread>(conversationKeys.messages(ROOM))!;

const confirmed = (clientMessageId: string, over: Partial<MessageDto> = {}): MessageDto => ({
  id: "900",
  conversationId: ROOM,
  senderId: "me",
  sender: null,
  isMine: true,
  type: "TEXT",
  text: null,
  system: null,
  attachment: { type: "IMAGE", url: `/api/v1/conversations/${ROOM}/messages/900/image` },
  createdAt: "2026-11-29T00:00:01Z",
  clientMessageId,
  ...over,
});

/** 비동기 단계(사진 준비 · 업로드 · 연결 대기)를 다 흘려보냄 */
const flush = () => new Promise((resolve) => setTimeout(resolve, 0));

describe("사진 보내기", () => {
  let qc: QueryClient;

  beforeEach(() => {
    qc = new QueryClient();
    qc.setQueryData<MessageThread>(conversationKeys.messages(ROOM), { items: [], olderCursor: null });
    realtime.connected = true;
    realtime.published = [];
    uploadImage.mockReset();
    prepareImage.mockClear();
  });

  it("보내는 중 말풍선(미리보기) → 줄인 사진을 채팅용으로 올림 → mediaId로 보냄 → 확인되면 서버 주소의 사진으로 바뀜", async () => {
    uploadImage.mockResolvedValue(77);
    const id = crypto.randomUUID();

    const sent = sendMessage(
      qc,
      ROOM,
      { text: "", attachment: { type: "IMAGE", file }, preview: { type: "IMAGE", url: "blob:preview" }, uploadImage },
      id,
    );

    expect(thread(qc).items).toMatchObject([{ status: "sending", attachment: { type: "IMAGE", url: "blob:preview" } }]);
    await flush();
    expect(prepareImage).toHaveBeenCalledWith(file);
    expect(uploadImage).toHaveBeenCalledWith(file);
    expect(realtime.published).toEqual([
      {
        destination: "/app/dm.send",
        body: { conversationId: ROOM, clientMessageId: id, text: "", attachment: { type: "IMAGE", mediaId: "77" } },
      },
    ]);

    handleEvent(qc, { type: "MESSAGE_CREATED", data: confirmed(id) });
    await expect(sent).resolves.toMatchObject({ id: "900" });
    expect(thread(qc).items).toMatchObject([
      { id: "900", attachment: { type: "IMAGE", url: "/api/v1/conversations/1/messages/900/image" } },
    ]);
    expect(thread(qc).items[0].status).toBeUndefined();
    // 확정된 사진은 다시 보낼 대상에서 빠짐
    expect(photoToRetry(id)).toBeNull();
  });

  it("업로드가 실패하면 보내지 않고 말풍선을 '실패'로, 그 오류로 거절", async () => {
    const error = new ApiError(503, "MEDIA_STORAGE_UNAVAILABLE", "지금은 사진을 올릴 수 없어요.");
    uploadImage.mockRejectedValue(error);
    const id = crypto.randomUUID();

    await expect(sendMessage(qc, ROOM, { text: "사진", attachment: { type: "IMAGE", file }, uploadImage }, id)).rejects.toBe(error);

    expect(realtime.published).toEqual([]);
    expect(thread(qc).items).toMatchObject([{ status: "failed" }]);
    expect(photoToRetry(id)).toEqual({ type: "IMAGE", file });
  });

  it("업로드 뒤 보내기에 실패하면, 다시 보낼 때 같은 clientMessageId로 이미 올린 사진(mediaId)을 다시 올리지 않고 씀", async () => {
    uploadImage.mockResolvedValue(77);
    realtime.connected = false;
    const id = crypto.randomUUID();

    await expect(sendMessage(qc, ROOM, { text: "", attachment: { type: "IMAGE", file }, uploadImage }, id)).rejects.toMatchObject({
      code: "REALTIME_UNAVAILABLE",
    });
    expect(uploadImage).toHaveBeenCalledTimes(1);

    realtime.connected = true;
    const retried = sendMessage(qc, ROOM, { text: "", attachment: photoToRetry(id), uploadImage }, id);
    await flush();

    expect(uploadImage).toHaveBeenCalledTimes(1);
    expect(realtime.published.at(-1)?.body.attachment).toEqual({ type: "IMAGE", mediaId: "77" });
    expect(thread(qc).items).toHaveLength(1);
    expect(thread(qc).items[0].status).toBe("sending");

    handleEvent(qc, { type: "MESSAGE_CREATED", data: confirmed(id) });
    await expect(retried).resolves.toMatchObject({ id: "900" });
  });

  it("업로드가 응답 없이 60초를 넘기면 보내지 않고 '실패'로 (다시 보내기로 넘어갈 수 있게)", async () => {
    vi.useFakeTimers();
    try {
      uploadImage.mockReturnValue(new Promise<number>(() => {}));
      const id = crypto.randomUUID();

      const sent = sendMessage(qc, ROOM, { text: "", attachment: { type: "IMAGE", file }, uploadImage }, id);
      const failed = expect(sent).rejects.toMatchObject({ code: "UPLOAD_TIMEOUT" });
      await vi.advanceTimersByTimeAsync(59_999);
      expect(thread(qc).items[0].status).toBe("sending");
      await vi.advanceTimersByTimeAsync(1);
      await failed;

      expect(realtime.published).toEqual([]);
      expect(thread(qc).items[0].status).toBe("failed");
      expect(photoToRetry(id)).toEqual({ type: "IMAGE", file });
    } finally {
      vi.useRealTimers();
    }
  });

  it("사진인데 업로드 함수를 넘기지 않으면 보내지 않고 거절", async () => {
    const id = crypto.randomUUID();

    await expect(sendMessage(qc, ROOM, { text: "", attachment: { type: "IMAGE", file } }, id)).rejects.toMatchObject({
      code: "PHOTO_UPLOAD_UNAVAILABLE",
    });
    expect(realtime.published).toEqual([]);
    expect(thread(qc).items[0].status).toBe("failed");
  });

  it("장소는 업로드 없이 장소 id로 글과 함께 보내고, 확인되면 서버의 장소 카드로 바뀜", async () => {
    const id = crypto.randomUUID();
    const place = {
      id: "6f1c2a9e-0000-4000-8000-000000000001",
      name: "대화 카페",
      address: "서울 성동구",
      region: "성수",
      lat: 37.5,
      lng: 127,
      category: "CAFE",
      isCustom: false,
      visibility: "PUBLIC",
      description: "",
      imageUrl: null,
      businessHours: null,
    } as const;

    const sent = sendMessage(qc, ROOM, { text: "여기 어때?", attachment: { type: "PLACE", placeId: place.id }, uploadImage }, id);
    await flush();

    expect(uploadImage).not.toHaveBeenCalled();
    expect(realtime.published[0].body).toEqual({
      conversationId: ROOM,
      clientMessageId: id,
      text: "여기 어때?",
      attachment: { type: "PLACE", placeId: place.id },
    });
    handleEvent(qc, { type: "MESSAGE_CREATED", data: confirmed(id, { text: "여기 어때?", attachment: { type: "PLACE", place } }) });
    await sent;
    expect(thread(qc).items[0]).toMatchObject({
      text: "여기 어때?",
      attachment: { type: "PLACE", place: { id: place.id, name: "대화 카페", location: { lat: 37.5, lng: 127 } } },
    });
  });

  it("게시물은 업로드 없이 게시물 id로 보내고, 서버가 보는 사람 기준 카드(볼 수 없으면 작성자만)로 바꿈", async () => {
    const id = crypto.randomUUID();
    const author = { id: "u-author", username: "author", nickname: "작성자", profileImageUrl: null };
    const preview = { type: "POST", author, post: { id: "77", imageUrl: null, excerpt: "게시물 본문" } } as const;

    const sent = sendMessage(qc, ROOM, { text: "", attachment: { type: "POST", postId: "77" }, preview, uploadImage }, id);
    expect(thread(qc).items[0]).toMatchObject({ status: "sending", attachment: preview });
    await flush();

    expect(uploadImage).not.toHaveBeenCalled();
    expect(realtime.published[0].body.attachment).toEqual({ type: "POST", postId: "77" });
    handleEvent(qc, { type: "MESSAGE_CREATED", data: confirmed(id, { attachment: { type: "POST", author, post: null } }) });
    await sent;
    expect(thread(qc).items[0].attachment).toEqual({ type: "POST", author, post: null });
  });

  it("글만 보내면 업로드 없이 attachment null", async () => {
    const id = crypto.randomUUID();

    const sent = sendMessage(qc, ROOM, { text: "안녕" }, id);
    await flush();

    expect(uploadImage).not.toHaveBeenCalled();
    expect(realtime.published[0].body).toEqual({ conversationId: ROOM, clientMessageId: id, text: "안녕", attachment: null });
    handleEvent(qc, { type: "MESSAGE_CREATED", data: confirmed(id, { text: "안녕", attachment: null }) });
    await sent;
  });
});
