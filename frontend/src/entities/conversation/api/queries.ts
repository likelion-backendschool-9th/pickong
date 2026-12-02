import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback, useEffect, useRef } from "react";
import { latestServerMessage, mergeMessages } from "../messageList";
import type { Conversation, Message, MessageAttachment, MessageThread, OutgoingAttachment } from "../model";
import { conversationApi, type SharedAttachmentType } from "./conversationApi";
import { conversationKeys } from "./keys";
import { photoGone, photoToRetry, sendMessage, type SendInput, type UploadImage } from "./realtime";

export { conversationKeys };

/*
 * 새 메시지 · 읽음은 실시간 이벤트(./realtime)가 캐시를 갱신하므로 주기적으로 다시 불러오지 않습니다.
 * 끊긴 동안 놓친 것은 다시 연결 · 탭 복귀 때 보충합니다.
 */

export const useConversations = () => useQuery({ queryKey: conversationKeys.list(), queryFn: conversationApi.list });

/**
 * 안 읽은 메시지 수 (하단바 배지).
 * 대화 목록과 다른 키로 따로 불러옵니다. 같은 데이터를 쓰면 메시지 화면이 서버 렌더(로딩 중)와
 * 하단바가 먼저 받아 둔 목록으로 다르게 그려져 hydration 불일치가 납니다.
 */
export const useUnreadMessageCount = () =>
  useQuery({ queryKey: conversationKeys.unread(), queryFn: conversationApi.unreadCount }).data ?? 0;

export const useConversation = (id: string) =>
  useQuery({ queryKey: conversationKeys.detail(id), queryFn: () => conversationApi.get(id) });

/** 대화방 메시지 (오래된 순). 처음에는 최신 한 페이지만 불러오고, 이전 내역은 useLoadOlderMessages로 앞에 붙입니다. */
export const useMessages = (id: string) =>
  useQuery({
    queryKey: conversationKeys.messages(id),
    queryFn: async (): Promise<MessageThread> => {
      const page = await conversationApi.messages(id);
      return { items: page.items, olderCursor: page.nextCursor };
    },
    // 실시간으로 받은 메시지와 보내는 중 말풍선이 캐시에만 있으므로, 화면을 다시 열 때 덮어쓰지 않게 합니다.
    staleTime: Infinity,
  });

export function useLoadOlderMessages(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const cursor = qc.getQueryData<MessageThread>(conversationKeys.messages(id))?.olderCursor;
      return cursor ? conversationApi.messages(id, cursor) : null;
    },
    onSuccess: (page) => {
      if (!page) return;
      qc.setQueryData<MessageThread>(conversationKeys.messages(id), (thread) =>
        thread ? { items: mergeMessages(thread.items, page.items), olderCursor: page.nextCursor } : thread,
      );
    },
  });
}

/**
 * 대화방을 보고 있는 동안, 서버에 저장된 마지막 메시지까지 읽음으로 표시합니다(탭이 보일 때만).
 * 조회만으로는 읽음이 되지 않으므로(backend 3장) 따로 보냅니다.
 * 마지막 메시지가 내 것이어도 보냅니다. 다른 탭 · 기기에서 답했거나 내가 만든 안내 메시지가 마지막이면 그 앞의 상대 메시지가
 * 안 읽음으로 남기 때문입니다. 서버의 읽음 위치는 뒤로 가지 않아 이미 읽은 위치면 아무것도 바뀌지 않습니다.
 */
export function useMarkReadWhileVisible(id: string, items: Message[] | undefined) {
  const qc = useQueryClient();
  const marked = useRef<string | null>(null);
  const last = items ? latestServerMessage(items) : null;
  const lastId = last ? last.id : null;

  const mark = useCallback(() => {
    if (!lastId || marked.current === lastId || document.visibilityState !== "visible") return;
    marked.current = lastId;
    conversationApi
      .markRead(id, lastId)
      .then(() => {
        qc.invalidateQueries({ queryKey: conversationKeys.unread() });
        qc.invalidateQueries({ queryKey: conversationKeys.list() });
        qc.invalidateQueries({ queryKey: conversationKeys.detail(id) });
      })
      .catch(() => {
        marked.current = null;
      });
  }, [id, lastId, qc]);

  useEffect(() => {
    mark();
    document.addEventListener("visibilitychange", mark);
    return () => document.removeEventListener("visibilitychange", mark);
  }, [mark]);
}

/**
 * 메시지 보내기 (STOMP). 실패하면 말풍선이 '실패'로 남고 retry로 같은 clientMessageId로 다시 보냅니다.
 * 사진을 보내려면 uploadImage(채팅용 업로드)를 넘깁니다. 조합은 화면에서 합니다(엔티티끼리 API 함수를 부르지 않음).
 */
export function useSendMessage(id: string, uploadImage?: UploadImage) {
  const qc = useQueryClient();
  return {
    send: (input: Omit<SendInput, "uploadImage">) => sendMessage(qc, id, { ...input, uploadImage }),
    retry: (message: Message) => {
      const attachment = toOutgoing(message);
      // 사진 파일이 없으면(새로고침 뒤) 사진 없이 보내지 않고 다시 고르게 합니다
      if (message.attachment?.type === "IMAGE" && !attachment) return Promise.reject(photoGone());
      return sendMessage(qc, id, { text: message.text, attachment, preview: message.attachment, uploadImage }, message.clientMessageId);
    },
  };
}

/** 다시 보낼 때 말풍선의 첨부를 보낼 형식으로 되돌립니다. 사진은 보내던 파일(이미 올렸으면 그 사진) */
function toOutgoing(message: Message): OutgoingAttachment | null {
  const attachment: MessageAttachment | null = message.attachment;
  if (attachment?.type === "IMAGE") return photoToRetry(message.clientMessageId);
  if (attachment?.type === "PLACE" && attachment.place) return { type: "PLACE", placeId: attachment.place.id };
  if (attachment?.type === "POST" && attachment.post) return { type: "POST", postId: attachment.post.id };
  return null;
}

/** 대화방 정보를 바꾸는 요청: 응답(최신 대화방)으로 상세 캐시를 바로 바꾸고 목록을 다시 불러옵니다. */
function useConversationMutation<T>(fn: (input: T) => Promise<Conversation>) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: (c) => {
      qc.setQueryData(conversationKeys.detail(c.id), c);
      qc.invalidateQueries({ queryKey: conversationKeys.list() });
    },
  });
}

/**
 * 이 대화방에서 공유한 사진 · 장소 (대화방 메뉴 · 모아 보기 화면). 최신이 앞에 오도록 펼쳐서 돌려줍니다.
 * 서버 페이지는 한 페이지 안에서 오래된 순이라 페이지마다 뒤집습니다.
 */
export const useSharedAttachments = (id: string, type: SharedAttachmentType) =>
  useInfiniteQuery({
    queryKey: conversationKeys.shared(id, type),
    queryFn: ({ pageParam }) => conversationApi.shared(id, type, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
    select: (data) => data.pages.flatMap((page) => [...page.items].reverse()),
  });

/** 그룹 만들기 (나 포함 3~10명) */
export const useCreateGroup = () => useConversationMutation(conversationApi.createGroup);

/** 그룹 이름(멤버 누구나) · 내 알림 끄기 */
export const useUpdateConversation = (id: string) =>
  useConversationMutation((input: { title?: string; muted?: boolean }) => conversationApi.update(id, input));

/** 그룹 대표 사진 바꾸기 (GROUP_IMAGE로 올린 사진 id) · 빼기 (null). 멤버 누구나 */
export const useChangeGroupImage = (id: string) =>
  useConversationMutation((mediaId: string | null) =>
    mediaId === null ? conversationApi.removeImage(id) : conversationApi.changeImage(id, mediaId),
  );

/** 그룹 초대(멤버 누구나, 아이디로) */
export const useInviteMembers = (id: string) => useConversationMutation((usernames: string[]) => conversationApi.invite(id, usernames));

/** 나가기: 이 대화방의 캐시를 지우고 목록 · 안 읽은 수를 다시 불러옵니다. */
export function useLeaveConversation(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => conversationApi.leave(id),
    onSuccess: () => {
      qc.removeQueries({ queryKey: conversationKeys.detail(id) });
      qc.removeQueries({ queryKey: conversationKeys.messages(id) });
      qc.invalidateQueries({ queryKey: conversationKeys.list() });
      qc.invalidateQueries({ queryKey: conversationKeys.unread() });
    },
  });
}

export function useStartConversation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: conversationApi.start,
    onSuccess: (c) => qc.setQueryData(conversationKeys.detail(c.id), c),
  });
}
