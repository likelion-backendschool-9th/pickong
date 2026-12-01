"use client";

import { ArrowUp, ImagePlus, MapPin, Plus, X } from "lucide-react";
import Link from "next/link";
import { Fragment, useEffect, useRef, useState, type ChangeEvent, type FormEvent, type KeyboardEvent } from "react";
import {
  ConversationAvatar,
  systemText,
  unreadBy,
  useConversation,
  useConversationRealtime,
  useLoadOlderMessages,
  useMarkReadWhileVisible,
  useMessages,
  useSendMessage,
  type Message,
  type MessageAttachment,
  type OutgoingAttachment,
} from "@/entities/conversation";
import { uploadPhoto } from "@/entities/media";
import { categoryLabel, useSavedPlaces, type Place } from "@/entities/place";
import { PlaceSearchPanel } from "@/features/place-search";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { formatClock, formatLongDate, localYmd } from "@/shared/lib/date";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Avatar, ErrorState, Photo, Skeleton, Thumb } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useUnblockInChat } from "./_api/unblockApi";

/** 채팅 사진 업로드 (비공개 저장소). 엔티티끼리는 API 함수를 부르지 않아 대화 엔티티에 여기서 넘깁니다 (frontend 5장 ※2) */
const uploadChatPhoto = (file: Blob) => uploadPhoto(file, "MESSAGE").then((photo) => photo.mediaId);

/**
 * DM 대화방: 날짜별로 묶은 말풍선 + 게시물 · 장소 공유 카드 + 하단 입력창.
 * 새 메시지는 실시간(STOMP)으로 받고, 보고 있는 동안 상대 메시지를 읽음으로 표시합니다.
 */
export function ChatScreen({ id }: { id: string }) {
  useConversationRealtime();
  const { data: conversation, isError: convError, error: convErr } = useConversation(id);
  const { data: thread, isPending, isError, error, refetch } = useMessages(id);
  const messages = thread?.items;
  const loadOlder = useLoadOlderMessages(id);
  useMarkReadWhileVisible(id, messages);
  const bottomRef = useRef<HTMLDivElement>(null);
  const lastId = messages?.at(-1)?.id;

  // 처음 열 때와 새 메시지가 올 때 맨 아래로 (이전 내역을 앞에 붙일 때는 그대로)
  useEffect(() => {
    if (lastId) bottomRef.current?.scrollIntoView({ block: "end" });
  }, [lastId]);

  const partner = conversation?.partner ?? null;
  const readPositions = conversation?.readPositions ?? [];
  const isGroup = conversation?.type === "GROUP";

  return (
    <div className="flex min-h-dvh flex-col">
      <TopBar
        backHref={routes.messages()}
        title={
          isGroup && conversation ? (
            // 그룹: 이름 · 인원을 누르면 채팅방 설정(이름 변경 · 초대 · 알림 · 나가기)
            <Link href={routes.groupChat(conversation.id)} className="inline-flex min-w-0 items-center gap-2">
              <ConversationAvatar conversation={conversation} size={28} />
              <span className="truncate">{conversation.title}</span>
              <span className="shrink-0 text-[13px] font-normal text-ink-faint tabular-nums">{conversation.memberCount}</span>
            </Link>
          ) : partner ? (
            <Link href={routes.user(partner.username)} className="inline-flex items-center gap-2">
              <Avatar src={partner.profileImageUrl} name={partner.username} size={28} />
              {partner.username}
            </Link>
          ) : (
            "메시지"
          )
        }
        className="border-b border-line"
      />

      <div className="flex-1 px-4 py-3" role="log" aria-label="메시지" aria-live="polite">
        {convError ? (
          <ErrorState message={errorMessage(convErr)} />
        ) : isPending ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-2/3" />
            <Skeleton className="ml-auto h-10 w-1/2" />
          </div>
        ) : isError ? (
          <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
        ) : !messages || messages.length === 0 ? (
          <p className="pt-10 text-center text-[13px] text-ink-faint">
            {isGroup ? "첫 메시지를 보내 보세요." : partner ? `${partner.username}님에게 첫 메시지를 보내 보세요.` : ""}
          </p>
        ) : (
          <ol className="space-y-1.5">
            {thread.olderCursor && (
              <li className="pb-2 text-center">
                <button
                  type="button"
                  onClick={() => loadOlder.mutate()}
                  disabled={loadOlder.isPending}
                  className="rounded-full bg-fill px-3 py-1.5 text-[12px] text-ink-sub active:bg-line disabled:text-ink-faint"
                >
                  {loadOlder.isPending ? "불러오는 중" : "이전 메시지 보기"}
                </button>
              </li>
            )}
            {messages.map((m, i) => {
              const prev = messages[i - 1];
              const next = messages[i + 1];
              const newDay = !prev || localYmd(prev.createdAt) !== localYmd(m.createdAt);
              // 같은 사람이 같은 분에 이어 보낸 글은 마지막에만 시각, 처음에만 사진(그룹은 아이디도). 안내 메시지에서 끊깁니다
              const sameSender = (a?: Message) => !!a && a.type === "TEXT" && a.senderId === m.senderId && a.isMine === m.isMine;
              const showTime = !sameSender(next) || formatClock(next!.createdAt) !== formatClock(m.createdAt);
              const showAvatar = !m.isMine && (!sameSender(prev) || newDay);
              return (
                <Fragment key={m.id}>
                  {newDay && (
                    <li className="py-3 text-center text-[12px] text-ink-faint" aria-label={formatLongDate(localYmd(m.createdAt))}>
                      {formatLongDate(localYmd(m.createdAt))}
                    </li>
                  )}
                  {m.type === "SYSTEM" && m.system ? (
                    <li className="py-2 text-center text-[12px] text-ink-faint">{systemText(m.system)}</li>
                  ) : (
                    <MessageItem
                      id={id}
                      message={m}
                      showTime={showTime}
                      unread={unreadBy(m, readPositions)}
                      avatar={showAvatar ? (m.sender ?? partner ?? undefined) : undefined}
                      senderName={isGroup && showAvatar ? m.sender?.username : undefined}
                    />
                  )}
                </Fragment>
              );
            })}
          </ol>
        )}
        <div ref={bottomRef} />
      </div>

      {conversation?.blockedByMe && partner ? (
        <BlockedNotice id={id} username={partner.username} />
      ) : (
        <Composer id={id} disabled={!conversation} />
      )}
    </div>
  );
}

/**
 * 내가 차단한 상대와의 1:1: 내역은 그대로 보이고, 입력창 대신 차단 해제 안내 (#256).
 * 상대가 나를 차단한 경우는 알리지 않으므로 입력창이 그대로이고, 보내면 '메시지를 보낼 수 없어요'가 뜹니다.
 */
function BlockedNotice({ id, username }: { id: string; username: string }) {
  const unblock = useUnblockInChat(id);
  const toast = useToast();
  return (
    <div className="sticky bottom-0 z-20 flex items-center gap-3 border-t border-line bg-bg px-4 py-3 pb-[calc(0.75rem+env(safe-area-inset-bottom))]">
      <p className="min-w-0 flex-1 text-[13px] text-ink-sub">차단한 회원이에요. 차단을 해제하면 메시지를 보낼 수 있어요.</p>
      <button
        type="button"
        onClick={() => unblock.mutate(username, { onError: (err) => toast({ message: errorMessage(err) }) })}
        disabled={unblock.isPending}
        className="shrink-0 rounded-full bg-fill px-3.5 py-2 text-[13px] font-bold text-ink active:bg-line disabled:text-ink-faint"
      >
        {unblock.isPending ? "해제하는 중" : "차단 해제"}
      </button>
    </div>
  );
}

function MessageItem({
  id,
  message: m,
  showTime,
  unread,
  avatar,
  senderName,
}: {
  id: string;
  message: Message;
  showTime: boolean;
  /** 이 메시지를 아직 안 읽은 사람 수 (0이면 숨김, 카카오톡처럼) */
  unread: number;
  avatar?: { username: string; profileImageUrl: string | null };
  /** 그룹에서 다른 사람의 연속 글 첫 말풍선 위에 보여 줄 아이디 */
  senderName?: string;
}) {
  return (
    <li className={cn("flex items-end gap-1.5", m.isMine ? "flex-row-reverse" : "flex-row", m.status === "sending" && "opacity-60")}>
      {!m.isMine && <span className="w-7 shrink-0">{avatar && <Avatar src={avatar.profileImageUrl} name={avatar.username} size={28} />}</span>}
      <div className={cn("flex max-w-[75%] flex-col gap-1", m.isMine ? "items-end" : "items-start")}>
        {senderName && <span className="px-1 text-[12px] text-ink-sub">{senderName}</span>}
        {m.attachment && <AttachmentCard attachment={m.attachment} />}
        {m.text && (
          <p
            className={cn(
              "rounded-[18px] px-3.5 py-2 text-[14px] leading-snug break-words whitespace-pre-wrap",
              m.isMine ? "rounded-br-md bg-primary text-on-primary" : "rounded-bl-md bg-fill text-ink",
            )}
          >
            {m.text}
          </p>
        )}
      </div>
      {m.status === "failed" ? (
        <RetryButton id={id} message={m} />
      ) : m.status === "sending" ? (
        <span className="shrink-0 pb-0.5 text-[10px] text-ink-faint">보내는 중</span>
      ) : (
        (unread > 0 || showTime) && (
          <span className={cn("flex shrink-0 flex-col pb-0.5 leading-tight", m.isMine ? "items-end" : "items-start")}>
            {unread > 0 && (
              <span className="text-[10px] font-bold text-primary-deep tabular-nums" aria-label={`안 읽은 사람 ${unread}명`}>
                {unread}
              </span>
            )}
            {showTime && (
              <time className="text-[10px] text-ink-faint" dateTime={m.createdAt}>
                {formatClock(m.createdAt)}
              </time>
            )}
          </span>
        )
      )}
    </li>
  );
}

/** 보내지 못한 메시지: 같은 clientMessageId로 다시 보내서 서버가 두 번 저장하지 않습니다. */
function RetryButton({ id, message }: { id: string; message: Message }) {
  const { retry } = useSendMessage(id, uploadChatPhoto);
  const toast = useToast();
  return (
    <button
      type="button"
      onClick={() => retry(message).catch((err) => toast({ message: errorMessage(err) }))}
      className="shrink-0 pb-0.5 text-[11px] font-bold text-danger"
    >
      전송 실패 · 다시 보내기
    </button>
  );
}

function AttachmentCard({ attachment }: { attachment: NonNullable<Message["attachment"]> }) {
  const box = "block w-56 overflow-hidden rounded-card border border-line bg-bg active:bg-fill";
  if (attachment.type === "IMAGE") {
    return (
      <a href={attachment.url} target="_blank" rel="noreferrer" className="relative block aspect-[4/3] w-56 overflow-hidden rounded-card bg-fill" aria-label="보낸 사진 크게 보기">
        <Photo src={attachment.url} alt="보낸 사진" sizes="224px" />
      </a>
    );
  }
  if (attachment.type === "POST") return <PostShareCard author={attachment.author} post={attachment.post} />;
  const place = attachment.place;
  if (!place) return <p className={cn(box, "px-3 py-2.5 text-[12px] text-ink-faint")}>찾을 수 없는 장소예요</p>;
  return (
    <Link href={routes.place(place.id)} className={cn(box, "flex items-center gap-2.5 p-2.5")}>
      <Thumb src={place.imageUrl} alt="" className="size-12" />
      <span className="min-w-0">
        <span className="block truncate text-[13px] font-bold">{place.name}</span>
        <span className="block text-[12px] text-ink-sub">
          {place.region} · {categoryLabel(place.category)}
        </span>
      </span>
    </Link>
  );
}

/**
 * 공유한 게시물: 위에 작성자(피드처럼 사진 · 아이디, 누르면 프로필), 아래에 게시물 또는 '볼 수 없는 게시물'.
 * 볼 수 없는 게시물(팔로워 공개 · 나만 보기 · 숨김 · 삭제)이어도 작성자는 보여서 프로필로 가 팔로우할 수 있습니다.
 */
function PostShareCard({ author, post }: Pick<Extract<MessageAttachment, { type: "POST" }>, "author" | "post">) {
  return (
    <div className="w-56 overflow-hidden rounded-card border border-line bg-bg">
      {author ? (
        <Link href={routes.user(author.username)} className="flex items-center gap-2 px-3 py-2 active:bg-fill">
          <Avatar src={author.profileImageUrl} name={author.username} size={24} />
          <span className="min-w-0 truncate text-[12px] font-bold">{author.username}</span>
        </Link>
      ) : null}
      {post ? (
        <Link href={routes.post(post.id)} className="block active:bg-fill">
          {post.imageUrl && <Thumb src={post.imageUrl} alt="" className="aspect-[4/3] w-full rounded-none" />}
          {post.excerpt && <span className="block truncate px-3 py-2 text-[12px] text-ink-sub">{post.excerpt}</span>}
        </Link>
      ) : (
        <p className={cn("px-3 py-2.5 text-[12px] text-ink-faint", author && "border-t border-line")}>볼 수 없는 게시물이에요</p>
      )}
    </div>
  );
}

/** 보내기 전 첨부. 사진은 고른 파일과 미리보기용 브라우저 임시 주소 (보낼 때 줄여서 올림) */
type Draft = { type: "IMAGE"; url: string; file: File } | { type: "PLACE"; place: Place };

/** 고를 수 있는 원본 크기. 보낼 때 1MB 안팎으로 줄이므로 서버 제한(10MB)보다 큰 휴대폰 원본도 받습니다 */
const MAX_IMAGE_MB = 30;

/**
 * 입력창: 왼쪽 + 버튼으로 사진 · 장소를 첨부하고, Enter로 보내고 Shift+Enter로 줄바꿈 (한글 조합 중 Enter는 무시).
 * 글 없이 첨부만 보낼 수도 있습니다.
 */
function Composer({ id, disabled }: { id: string; disabled: boolean }) {
  const [text, setText] = useState("");
  const [draft, setDraft] = useState<Draft | null>(null);
  const [sheet, setSheet] = useState<"menu" | "place" | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const { send } = useSendMessage(id, uploadChatPhoto);
  const toast = useToast();
  const { data: saved = [] } = useSavedPlaces();
  const canSend = !disabled && (text.trim().length > 0 || !!draft);

  const clearDraft = () => {
    if (draft?.type === "IMAGE") URL.revokeObjectURL(draft.url);
    setDraft(null);
  };

  const pickImage = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    if (!file.type.startsWith("image/")) return toast({ message: "사진 파일만 보낼 수 있어요" });
    if (file.size > MAX_IMAGE_MB * 1024 * 1024) return toast({ message: `사진은 ${MAX_IMAGE_MB}MB까지 보낼 수 있어요` });
    clearDraft();
    setDraft({ type: "IMAGE", url: URL.createObjectURL(file), file });
  };

  const submit = (e?: FormEvent) => {
    e?.preventDefault();
    if (!canSend) return;
    const attachment: OutgoingAttachment | null = !draft
      ? null
      : draft.type === "IMAGE"
        ? { type: "IMAGE", file: draft.file }
        : { type: "PLACE", placeId: draft.place.id };
    const preview: MessageAttachment | null = !draft
      ? null
      : draft.type === "IMAGE"
        ? { type: "IMAGE", url: draft.url }
        : { type: "PLACE", place: draft.place };
    // 보내는 중 말풍선이 바로 생기므로 입력창은 바로 비웁니다. 사진은 줄이고 올린 뒤 보내고, 실패하면 말풍선에 '다시 보내기'가 남습니다.
    send({ text: text.trim(), attachment, preview }).catch((err) => toast({ message: errorMessage(err) }));
    setText("");
    setDraft(null); // 보낸 사진의 임시 주소는 말풍선에서 계속 쓰고, 확정되면 해제합니다.
  };

  const onKeyDown = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === "Enter" && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault();
      submit();
    }
  };

  return (
    <div className="sticky bottom-0 z-20 border-t border-line bg-bg pb-[env(safe-area-inset-bottom)]">
      {draft && (
        <div className="flex items-center gap-2.5 px-3 pt-2">
          {draft.type === "IMAGE" ? (
            <span className="relative size-14 shrink-0 overflow-hidden rounded-lg bg-fill">
              <Photo src={draft.url} alt="첨부할 사진" sizes="56px" />
            </span>
          ) : (
            <Thumb src={draft.place.imageUrl} alt="" className="size-14" />
          )}
          <span className="min-w-0 flex-1">
            <span className="block text-[12px] text-ink-faint">{draft.type === "IMAGE" ? "사진 첨부" : "장소 첨부"}</span>
            {draft.type === "PLACE" && (
              <span className="block truncate text-[14px] font-bold">
                {draft.place.name} <span className="font-normal text-ink-sub">· {draft.place.region}</span>
              </span>
            )}
          </span>
          <button
            type="button"
            onClick={clearDraft}
            aria-label="첨부 빼기"
            className="inline-flex size-9 shrink-0 items-center justify-center rounded-full text-ink-sub active:bg-fill"
          >
            <X size={18} />
          </button>
        </div>
      )}
      <form onSubmit={submit} className="flex items-end gap-2 px-3 py-2">
        <button
          type="button"
          onClick={() => setSheet("menu")}
          disabled={disabled}
          aria-label="사진 · 장소 첨부"
          aria-haspopup="dialog"
          className="inline-flex size-10 shrink-0 items-center justify-center rounded-full bg-fill text-ink active:bg-line disabled:text-ink-faint"
        >
          <Plus size={22} strokeWidth={2} />
        </button>
        <textarea
          value={text}
          onChange={(e) => setText(e.target.value)}
          onKeyDown={onKeyDown}
          rows={1}
          maxLength={1000}
          placeholder="메시지 보내기"
          aria-label="메시지 입력"
          className="field-sizing-content max-h-32 min-h-10 flex-1 resize-none rounded-[20px] bg-fill px-4 py-2.5 text-[14px] leading-snug outline-none placeholder:text-ink-faint"
        />
        <button
          type="submit"
          disabled={!canSend}
          aria-label="보내기"
          className="inline-flex size-10 shrink-0 items-center justify-center rounded-full bg-primary text-on-primary disabled:bg-fill disabled:text-ink-faint"
        >
          <ArrowUp size={20} strokeWidth={2.4} />
        </button>
      </form>

      <input ref={fileRef} type="file" accept="image/*" onChange={pickImage} className="hidden" aria-hidden tabIndex={-1} />

      <BottomSheet open={sheet === "menu"} onClose={() => setSheet(null)} title="첨부">
        <div className="grid grid-cols-2 gap-3 pb-2">
          <button
            type="button"
            onClick={() => {
              setSheet(null);
              fileRef.current?.click();
            }}
            className="flex flex-col items-center gap-2 rounded-card bg-soft py-5 text-[14px] font-bold text-ink active:bg-selected"
          >
            <ImagePlus size={26} className="text-primary-deep" />
            사진
          </button>
          <button
            type="button"
            onClick={() => setSheet("place")}
            className="flex flex-col items-center gap-2 rounded-card bg-soft py-5 text-[14px] font-bold text-ink active:bg-selected"
          >
            <MapPin size={26} className="text-primary-deep" />
            장소
          </button>
        </div>
      </BottomSheet>

      <BottomSheet open={sheet === "place"} onClose={() => setSheet(null)} title="보낼 장소" className="h-[85dvh]">
        {sheet === "place" && (
          <PlaceSearchPanel
            autoFocus
            recentTitle="내가 저장한 장소"
            recent={saved.map((s) => ({ place: s.place, note: `${s.place.region} · ${categoryLabel(s.place.category)}` }))}
            onSelect={(place) => {
              clearDraft();
              setDraft({ type: "PLACE", place });
              setSheet(null);
            }}
          />
        )}
      </BottomSheet>
    </div>
  );
}
