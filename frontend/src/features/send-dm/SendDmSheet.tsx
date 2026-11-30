"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Search } from "lucide-react";
import { useState } from "react";
import {
  ConversationAvatar,
  conversationApi,
  conversationKeys,
  conversationName,
  matchesConversation,
  sendMessage,
  useConversationRealtime,
  useConversations,
  type Conversation,
  type MessageAttachment,
  type OutgoingAttachment,
} from "@/entities/conversation";
import { useUserSearch } from "@/entities/user";
import { useDebounced } from "@/shared/lib/useDebounced";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Avatar, Spinner } from "@/shared/ui/display";
import { Input } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";

interface Target {
  /** 목록 키 · 보내는 중 표시용 */
  key: string;
  /** 보여 줄 이름 (1:1은 아이디, 그룹은 이름) */
  label: string;
  /** 아직 대화하지 않은 사람: 대화방을 열 아이디 */
  username?: string;
  profileImageUrl: string | null;
  /** 이미 있는 대화방 (1:1 · 그룹) */
  conversation?: Conversation;
}

/** 함께 보낼 공유 카드 (게시물 등). 업로드가 필요 없는 첨부만 받습니다 */
export interface DmShare {
  attachment: Exclude<OutgoingAttachment, { type: "IMAGE" }>;
  /** 보내는 중 말풍선에 보여 줄 카드 */
  preview: MessageAttachment;
  /** 시트 위에 보여 줄 보낼 내용 한 줄 */
  summary: string;
}

/**
 * DM으로 보내기: 받을 사람을 고르면 대화방을 열거나 만들어 메시지로 보냅니다. text(글) 또는 share(공유 카드)를 보냅니다.
 * 최근 대화한 사람이 먼저 보이고, 검색하면 아직 대화하지 않은 사람도 찾을 수 있습니다.
 */
export function SendDmSheet({
  open,
  onClose,
  text = "",
  share,
  title = "DM으로 보내기",
}: {
  open: boolean;
  onClose: () => void;
  text?: string;
  share?: DmShare;
  title?: string;
}) {
  return (
    <BottomSheet open={open} onClose={onClose} title={title} className="h-[85dvh]">
      {open && <Picker text={text} share={share} onDone={onClose} />}
    </BottomSheet>
  );
}

function Picker({ text, share, onDone }: { text: string; share?: DmShare; onDone: () => void }) {
  // 게시물 · 장소 화면처럼 하단바가 없는 곳에서도 열리므로, 보내기 확인을 받을 연결을 여기서도 켭니다.
  useConversationRealtime();
  const [query, setQuery] = useState("");
  const debounced = useDebounced(query.trim());
  const { data: conversations = [] } = useConversations();
  const { data: users, isFetching } = useUserSearch(debounced);
  const qc = useQueryClient();
  const toast = useToast();

  const send = useMutation({
    mutationFn: async (target: Target) => {
      const id = target.conversation?.id ?? (await conversationApi.start(target.username!)).id;
      await sendMessage(qc, id, { text, attachment: share?.attachment, preview: share?.preview });
    },
    onSuccess: (_r, target) => {
      qc.invalidateQueries({ queryKey: conversationKeys.all });
      toast({ message: target.conversation?.type === "GROUP" ? `‘${target.label}’에 보냈어요` : `${target.label}님에게 보냈어요` });
      onDone();
    },
    onError: (e) => toast({ message: errorMessage(e) }),
  });

  // 1:1로 이미 대화 중인 사람은 검색 결과에서 빼고, 그 대화방으로 보냅니다.
  const talking = new Set(conversations.flatMap((c) => (c.partner ? [c.partner.id] : [])));
  const targets: Target[] = [
    ...conversations
      .filter((c) => matchesConversation(c, query))
      .map((c) => ({ key: c.id, label: conversationName(c), profileImageUrl: c.partner?.profileImageUrl ?? null, conversation: c })),
    ...(query.trim() ? (users ?? []).filter((u) => !u.isMe && !talking.has(u.id)) : []).map((u) => ({
      key: `user:${u.username}`,
      label: u.username,
      username: u.username,
      profileImageUrl: u.profileImageUrl,
    })),
  ];

  return (
    <div>
      <div className="relative">
        <Search size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2 text-ink-faint" />
        <Input
          type="search"
          autoFocus
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="받을 사람 검색"
          aria-label="받을 사람 검색"
          className="pl-10"
        />
        {isFetching && <Spinner className="absolute top-1/2 right-3.5 size-4 -translate-y-1/2" />}
      </div>

      <p className="mt-3 rounded-card bg-fill px-3 py-2.5 text-[12px] whitespace-pre-line text-ink-sub">{share?.summary ?? text}</p>

      <h3 className="mt-4 mb-1 text-[13px] font-bold">{query.trim() ? "검색 결과" : "최근 대화"}</h3>
      {targets.length === 0 ? (
        <p className="py-6 text-center text-[13px] text-ink-sub">
          {query.trim() ? (isFetching || debounced !== query.trim() ? "찾는 중…" : `‘${query.trim()}’와 일치하는 사람이 없어요`) : "이름으로 받을 사람을 찾아 보세요."}
        </p>
      ) : (
        <ul>
          {targets.map((t) => (
            <li key={t.key} className="flex items-center gap-3 py-2">
              {t.conversation ? (
                <ConversationAvatar conversation={t.conversation} size={40} />
              ) : (
                <Avatar src={t.profileImageUrl} name={t.label} size={40} />
              )}
              <span className="min-w-0 flex-1">
                <span className="block truncate text-[14px] font-bold">{t.label}</span>
              </span>
              <button
                type="button"
                disabled={send.isPending}
                onClick={() => send.mutate(t)}
                className="h-8 shrink-0 rounded-full bg-primary px-3.5 text-[13px] font-bold text-on-primary disabled:bg-fill disabled:text-ink-faint"
              >
                {send.isPending && send.variables?.key === t.key ? "보내는 중" : "보내기"}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
