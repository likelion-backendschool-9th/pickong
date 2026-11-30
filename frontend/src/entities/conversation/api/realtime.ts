"use client";

import { useQueryClient, type QueryClient } from "@tanstack/react-query";
import { useEffect } from "react";
import { ApiError } from "@/shared/api/errors";
import { prepareImage } from "@/shared/lib/image";
import { realtime } from "@/shared/realtime/connection";
import { latestServerMessage, markFailed, markSending, mergeMessages, pendingId, upsertMessage } from "../messageList";
import type { Conversation, Message, MessageAttachment, MessageThread, OutgoingAttachment } from "../model";
import { advanceRead } from "../readReceipts";
import { conversationApi, type MessagePage } from "./conversationApi";
import type { DmEventDto, StompErrorDto } from "./dto";
import { toMessage } from "./mapper";
import { conversationKeys } from "./keys";

/**
 * 대화 실시간 (common_blueprint 5.9, frontend_blueprint 8.8).
 * - /user/queue/dm 이벤트를 TanStack Query 캐시에 반영합니다. 컴포넌트는 이벤트를 직접 구독하지 않습니다.
 * - (재)연결 · 탭 복귀 때 HTTP로 다시 맞춥니다(목록 · 안 읽은 수 · 열어 둔 대화방은 after로 보충).
 * - 보내기는 STOMP /app/dm.send. 보내는 중 말풍선을 먼저 넣고, 서버 확인(MESSAGE_CREATED)이 오면 바꿉니다.
 */

const DM = "/user/queue/dm";
const ERRORS = "/user/queue/errors";
const SEND = "/app/dm.send";
/** 이 시간 안에 서버 확인이 없으면 실패로 표시 (다시 보낼 때는 같은 clientMessageId) */
const CONFIRM_TIMEOUT_MS = 10_000;
const CONNECT_TIMEOUT_MS = 5_000;
/** 사진 준비 · 업로드가 이 시간 안에 끝나지 않으면 실패로 표시 (응답 없이 멈춰도 '다시 보내기'로 넘어가게) */
const UPLOAD_TIMEOUT_MS = 60_000;

const NOT_CONNECTED = () => new ApiError(0, "REALTIME_UNAVAILABLE", "연결이 끊겼어요. 잠시 후 다시 보내 주세요.");
const TIMED_OUT = () => new ApiError(0, "MESSAGE_TIMEOUT", "메시지를 보내지 못했어요. 다시 보내 주세요.");
const UPLOAD_TIMED_OUT = () => new ApiError(0, "UPLOAD_TIMEOUT", "사진을 올리지 못했어요. 다시 보내 주세요.");

interface Pending {
  conversationId: string;
  resolve: (message: Message) => void;
  reject: (error: ApiError) => void;
}

/** 서버 확인을 기다리는 메시지 (clientMessageId → 기다리는 쪽) */
const pending = new Map<string, Pending>();

const updateThread = (qc: QueryClient, conversationId: string, update: (items: Message[]) => Message[]) =>
  qc.setQueryData<MessageThread>(conversationKeys.messages(conversationId), (thread) =>
    thread ? { ...thread, items: update(thread.items) } : thread,
  );

/** 목록 미리보기 · 안 읽은 수 · 대화방 상세를 다시 불러오게 합니다 (메시지 내역은 캐시에 직접 넣으므로 제외). */
const refreshSummaries = (qc: QueryClient, conversationId?: string) => {
  qc.invalidateQueries({ queryKey: conversationKeys.list() });
  qc.invalidateQueries({ queryKey: conversationKeys.unread() });
  qc.invalidateQueries({ queryKey: conversationId ? conversationKeys.detail(conversationId) : [...conversationKeys.all, "detail"] });
};

/** 대화방 상세 캐시의 읽음 위치를 바로 옮겨 숫자가 즉시 줄게 합니다 (상세도 곧 다시 불러옴). */
const advanceInDetail = (qc: QueryClient, conversationId: string, userId: string, messageId: string) =>
  qc.setQueryData<Conversation>(conversationKeys.detail(conversationId), (c) =>
    c ? { ...c, readPositions: advanceRead(c.readPositions, userId, messageId) } : c,
  );

/** /user/queue/dm 이벤트 하나를 캐시에 반영합니다. 밖에서는 테스트만 부릅니다 (index.ts로 내보내지 않음). */
export function handleEvent(qc: QueryClient, event: DmEventDto) {
  if (event.type === "MESSAGE_CREATED") {
    const message = toMessage((event as Extract<DmEventDto, { type: "MESSAGE_CREATED" }>).data);
    updateThread(qc, message.conversationId, (items) => upsertMessage(items, message));
    // 보낸 사람은 자기 메시지까지 읽은 것 (서버도 보낼 때 그렇게 저장)
    if (message.type === "TEXT") advanceInDetail(qc, message.conversationId, message.senderId, message.id);
    if (message.isMine && message.clientMessageId) pending.get(message.clientMessageId)?.resolve(message);
    refreshSummaries(qc, message.conversationId);
  } else if (event.type === "READ_UPDATED") {
    const { conversationId, userId, lastReadMessageId } = (event as Extract<DmEventDto, { type: "READ_UPDATED" }>).data;
    advanceInDetail(qc, conversationId, userId, lastReadMessageId);
    refreshSummaries(qc, conversationId);
  } else if (event.type === "CONVERSATION_UPDATED") {
    // 읽음 · 대화방 정보(이름 · 참여자, 나간 대화방) 변경: 목록 · 안 읽은 수 · 상세를 다시 불러옵니다
    const { conversationId } = event.data as { conversationId: string };
    refreshSummaries(qc, conversationId);
  }
}

function handleError(error: StompErrorDto) {
  if (!error.clientMessageId) return;
  pending.get(error.clientMessageId)?.reject(new ApiError(error.status, error.code, error.message));
}

/** 끊긴 동안의 이벤트는 다시 오지 않으므로 HTTP로 보충합니다. */
async function resync(qc: QueryClient) {
  refreshSummaries(qc);
  const threads = qc.getQueryCache().findAll({ queryKey: [...conversationKeys.all, "messages"] });
  await Promise.all(
    threads.map(async (query) => {
      const conversationId = query.queryKey[2] as string;
      const last = latestServerMessage((query.state.data as MessageThread | undefined)?.items ?? []);
      if (!last) return qc.invalidateQueries({ queryKey: query.queryKey });
      let after: string | null = last.id;
      while (after) {
        const page: MessagePage | null = await conversationApi.messagesAfter(conversationId, after).catch(() => null);
        if (!page) return;
        updateThread(qc, conversationId, (items) => mergeMessages(items, page.items));
        after = page.nextCursor;
      }
    }),
  );
}

let installs = 0;
let uninstall: (() => void) | null = null;

function install(qc: QueryClient) {
  installs += 1;
  if (installs > 1) return;
  const release = realtime.acquire();
  // 연결 실패 뒤에는 핸드셰이크와 같은 보안 필터를 거치는 API로 상태를 확인합니다. 401은 재발급, 403은 재동의 화면으로 (공통 처리)
  realtime.setProbe(() =>
    qc.fetchQuery({ queryKey: conversationKeys.unread(), queryFn: conversationApi.unreadCount, staleTime: 0 }),
  );
  const offDm = realtime.subscribe(DM, (body) => handleEvent(qc, body as DmEventDto));
  const offErrors = realtime.subscribe(ERRORS, (body) => handleError(body as StompErrorDto));
  const offConnected = realtime.onConnected(() => void resync(qc));
  const onVisible = () => {
    if (document.visibilityState !== "visible") return;
    // 401 · 403으로 연결이 멈춘 뒤 다시 돌아왔다면 다시 연결합니다 (연결되면 onConnected가 다시 맞춤)
    realtime.wake();
    void resync(qc);
  };
  document.addEventListener("visibilitychange", onVisible);
  uninstall = () => {
    document.removeEventListener("visibilitychange", onVisible);
    offConnected();
    offErrors();
    offDm();
    realtime.setProbe(null);
    release();
  };
}

function uninstallOnce() {
  installs -= 1;
  if (installs > 0) return;
  uninstall?.();
  uninstall = null;
}

/** 대화 실시간을 켭니다. 하단바 · 대화방처럼 대화를 보여 주는 곳에서 부릅니다(여러 곳에서 불러도 연결 · 구독은 하나). */
export function useConversationRealtime() {
  const qc = useQueryClient();
  useEffect(() => {
    install(qc);
    return uninstallOnce;
  }, [qc]);
}

export interface SendInput {
  text: string;
  /** 서버로 보내는 첨부. 사진은 고른 파일(보낼 때 줄이고 올림), 장소는 장소 id(공개 id), 게시물은 게시물 id */
  attachment?: OutgoingAttachment | null;
  /** 보내는 중 말풍선에 보여 줄 첨부 (사진은 브라우저 임시 주소) */
  preview?: MessageAttachment | null;
  /** 줄인 사진을 채팅용으로 올리고 사진 id를 돌려주는 함수. 사진을 보낼 때만 필요합니다 */
  uploadImage?: UploadImage;
}

/**
 * 채팅 사진 업로드. 엔티티끼리는 API 함수를 부르지 않으므로(frontend 5장 ※2) 이 엔티티는 media를 import하지 않고,
 * 위 계층(대화방 화면)이 uploadPhoto(file, "MESSAGE")를 넘겨 조합합니다.
 */
export type UploadImage = (file: Blob) => Promise<number>;

/** 사진을 보내는데 업로드 함수를 넘기지 않음 (조합하는 쪽의 실수) */
const NO_UPLOADER = () => new ApiError(0, "PHOTO_UPLOAD_UNAVAILABLE", "지금은 사진을 보낼 수 없어요.");

/** 제한 시간 안에 끝나지 않으면 그 오류로 거절 */
function within<T>(work: Promise<T>, ms: number, timedOut: () => ApiError): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const timeout = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(timedOut()), ms);
  });
  return Promise.race([work, timeout]).finally(() => clearTimeout(timer));
}

/**
 * 보내는 중인 사진 (clientMessageId → 고른 파일 · 올린 사진 id · 미리보기 주소).
 * 다시 보낼 때 이미 올린 사진은 다시 올리지 않습니다(업로드 주소는 한 번만 쓸 수 있고, 저장소에 쓰지 않는 파일이 남음).
 * 확정되면 지우고 미리보기 주소를 해제합니다.
 */
const outgoingPhotos = new Map<string, { file: Blob; mediaId: number | null; previewUrl: string | null }>();

/** 실패한 사진 메시지를 다시 보낼 첨부. 새로고침 등으로 파일이 없으면 null(사진을 다시 골라야 함) */
export function photoToRetry(clientMessageId: string | undefined): OutgoingAttachment | null {
  const photo = clientMessageId ? outgoingPhotos.get(clientMessageId) : undefined;
  return photo ? { type: "IMAGE", file: photo.file } : null;
}

/** 다시 보낼 사진 파일이 없을 때 (새로고침 뒤 등) */
export const photoGone = () => new ApiError(0, "PHOTO_GONE", "사진을 다시 골라 보내 주세요.");

/** 보낼 첨부를 STOMP 형식으로: 사진은 줄이고(EXIF 제거) 채팅용으로 올린 뒤 mediaId. 준비 · 업로드는 60초 안에 끝나야 함 */
async function toSendAttachment(clientMessageId: string, input: SendInput, preview: string | null) {
  const { attachment, uploadImage } = input;
  if (!attachment) return null;
  if (attachment.type === "PLACE") return { type: "PLACE", placeId: attachment.placeId };
  if (attachment.type === "POST") return { type: "POST", postId: attachment.postId };
  const photo = outgoingPhotos.get(clientMessageId) ?? { file: attachment.file, mediaId: null, previewUrl: preview };
  outgoingPhotos.set(clientMessageId, photo);
  if (photo.mediaId === null) {
    if (!uploadImage) throw NO_UPLOADER();
    photo.mediaId = await within(prepareImage(photo.file).then(uploadImage), UPLOAD_TIMEOUT_MS, UPLOAD_TIMED_OUT);
  }
  return { type: "IMAGE", mediaId: String(photo.mediaId) };
}

function forgetPhoto(clientMessageId: string) {
  const photo = outgoingPhotos.get(clientMessageId);
  if (!photo) return;
  outgoingPhotos.delete(clientMessageId);
  if (photo.previewUrl?.startsWith("blob:")) URL.revokeObjectURL(photo.previewUrl);
}

/**
 * 메시지를 보냅니다. 보내는 중 말풍선을 먼저 넣고, (사진이면 준비 · 업로드한 뒤) 보내고, 서버 확인이 오면 저장된 메시지를 돌려줍니다.
 * 실패(사진 준비 · 업로드 · 서버 오류 · 시간 초과 · 연결 없음)하면 말풍선을 '실패'로 바꾸고 ApiError로 거절합니다.
 * 다시 보낼 때는 같은 clientMessageId를 넘깁니다(서버가 두 번 저장하지 않고, 이미 올린 사진은 다시 올리지 않음).
 * 확인 대기(10초)는 보낸 뒤부터 셉니다(느린 회선에서 사진 업로드 시간 때문에 실패로 보이지 않게). 사진 준비 · 업로드는 따로 60초까지 기다립니다.
 */
export function sendMessage(
  qc: QueryClient,
  conversationId: string,
  input: SendInput,
  clientMessageId: string = crypto.randomUUID(),
): Promise<Message> {
  const optimistic: Message = {
    id: pendingId(clientMessageId),
    conversationId,
    senderId: "",
    sender: null,
    isMine: true,
    type: "TEXT",
    text: input.text,
    system: null,
    attachment: input.preview ?? null,
    createdAt: new Date().toISOString(),
    clientMessageId,
    status: "sending",
  };
  updateThread(qc, conversationId, (items) =>
    items.some((m) => m.id === optimistic.id) ? markSending(items, clientMessageId) : upsertMessage(items, optimistic),
  );

  const release = realtime.acquire();
  return new Promise<Message>((resolve, reject) => {
    let timer: ReturnType<typeof setTimeout> | undefined;
    let settled = false;
    const settle = () => {
      settled = true;
      clearTimeout(timer);
      pending.delete(clientMessageId);
      release();
    };
    const fail = (error: ApiError) => {
      if (settled) return;
      settle();
      updateThread(qc, conversationId, (items) => markFailed(items, clientMessageId));
      reject(error);
    };
    pending.set(clientMessageId, {
      conversationId,
      resolve: (message) => {
        if (settled) return;
        settle();
        forgetPhoto(clientMessageId);
        resolve(message);
      },
      reject: fail,
    });
    const preview = input.preview?.type === "IMAGE" ? input.preview.url : null;
    toSendAttachment(clientMessageId, input, preview)
      .then(async (attachment) => {
        await realtime.whenConnected(CONNECT_TIMEOUT_MS).catch(() => Promise.reject(NOT_CONNECTED()));
        if (settled) return;
        timer = setTimeout(() => fail(TIMED_OUT()), CONFIRM_TIMEOUT_MS);
        const sent = realtime.publish(SEND, { conversationId, clientMessageId, text: input.text, attachment });
        if (!sent) fail(NOT_CONNECTED());
      })
      .catch((error: unknown) => fail(error instanceof ApiError ? error : NOT_CONNECTED()));
  });
}
