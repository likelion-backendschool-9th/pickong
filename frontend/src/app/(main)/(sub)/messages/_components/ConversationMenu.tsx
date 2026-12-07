"use client";

import { ChevronRight, LogOut, Menu, UserPlus } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import {
  conversationName,
  GROUP_MAX_MEMBERS,
  useInviteMembers,
  useLeaveConversation,
  useSharedAttachments,
  useUpdateConversation,
  type Conversation,
  type SharedAttachmentType,
} from "@/entities/conversation";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Switch } from "@/shared/ui/controls";
import { Notice, Skeleton } from "@/shared/ui/display";
import { SideSheet } from "@/shared/ui/SideSheet";
import { useToast } from "@/shared/ui/Toast";
import { remainingSeats, type PickedUser } from "../_lib/group";
import { SharedTiles } from "./SharedTiles";
import { UsernamePicker } from "./UsernamePicker";

/**
 * 대화방 오른쪽 위 ≡ 메뉴. 내 프로필의 메뉴처럼 오른쪽에서 밀려 나오는 패널입니다.
 * 1:1: 채팅방 알림(스위치) · 공유한 장소 · 사진(최근 6개) · 채팅방 나가기. 그룹은 여기에 채팅방 편집(설정 화면) · 친구 초대하기.
 * 초대 · 나가기는 패널을 닫고 아래에서 올라오는 창을 띄웁니다.
 */
export function ConversationMenu({ conversation: c }: { conversation: Conversation }) {
  const router = useRouter();
  const toast = useToast();
  const update = useUpdateConversation(c.id);
  const [menuOpen, setMenuOpen] = useState(false);
  const [sheet, setSheet] = useState<"invite" | "leave" | null>(null);
  const isGroup = c.type === "GROUP";
  const seats = remainingSeats(c.memberCount);

  const openSheet = (next: "invite" | "leave") => {
    setMenuOpen(false);
    setSheet(next);
  };

  return (
    <>
      <button
        type="button"
        onClick={() => setMenuOpen(true)}
        aria-label="채팅방 메뉴"
        aria-haspopup="dialog"
        aria-expanded={menuOpen}
        className="mr-1 inline-flex size-10 items-center justify-center rounded-full text-ink active:bg-fill"
      >
        <Menu size={23} strokeWidth={1.7} />
      </button>

      <SideSheet open={menuOpen} onClose={() => setMenuOpen(false)} title={conversationName(c)}>
        {/* 나가기는 패널 오른쪽 아래에 고정 (내용이 길어 스크롤해도 아래에 붙어 있음) */}
        <div className="flex min-h-full flex-col">
          <div className="px-5 pt-3">
            <div className="flex items-center gap-3 rounded-card bg-soft px-4 py-3.5">
              <div className="min-w-0 flex-1">
                <p className="text-[14px] font-bold">채팅방 알림</p>
                <p className="text-[12px] text-ink-sub">{c.muted ? "이 채팅방의 새 메시지 알림을 받지 않아요" : "새 메시지가 오면 알려 드려요"}</p>
              </div>
              <Switch
                label="채팅방 알림"
                hideLabel
                checked={!c.muted}
                onChange={(on) => update.mutate({ muted: !on }, { onError: (error) => toast({ message: errorMessage(error) }) })}
              />
            </div>
          </div>

          <SharedPreview id={c.id} type="PLACE" onNavigate={() => setMenuOpen(false)} />
          <SharedPreview id={c.id} type="IMAGE" onNavigate={() => setMenuOpen(false)} />

          {isGroup && (
            <ul className="mt-4 divide-y divide-line border-t border-line px-5">
              <li>
                <Link href={routes.groupChat(c.id)} onClick={() => setMenuOpen(false)} className="flex min-h-16 items-center gap-3 py-3">
                  <span className="min-w-0 flex-1">
                    <span className="block text-[15px] font-bold">채팅방 편집</span>
                    <span className="block text-[12px] text-ink-sub">사진 · 이름 · 참여자</span>
                  </span>
                  <ChevronRight size={18} className="text-ink-faint" />
                </Link>
              </li>
              <li>
                <button
                  type="button"
                  onClick={() => openSheet("invite")}
                  disabled={seats === 0}
                  className="flex min-h-16 w-full items-center gap-3 py-3 text-left disabled:text-ink-faint"
                >
                  <span className="min-w-0 flex-1">
                    <span className="block text-[15px] font-bold">친구 초대하기</span>
                    <span className="block text-[12px] text-ink-sub">
                      {seats === 0 ? "인원이 가득 찼어요" : `지금 ${c.memberCount}명 · 최대 ${GROUP_MAX_MEMBERS}명`}
                    </span>
                  </span>
                  <UserPlus size={18} className="text-ink-faint" />
                </button>
              </li>
            </ul>
          )}

          <div className="sticky bottom-0 mt-auto flex justify-end bg-bg px-5 pt-3 pb-5">
            <button
              type="button"
              onClick={() => openSheet("leave")}
              className="inline-flex items-center gap-1.5 rounded-full px-2 py-1.5 text-[14px] font-medium text-danger active:bg-fill"
            >
              <LogOut size={16} /> 채팅방 나가기
            </button>
          </div>
        </div>
      </SideSheet>

      {isGroup && (
        <BottomSheet open={sheet === "invite"} onClose={() => setSheet(null)} title="친구 초대">
          {sheet === "invite" && <InviteForm g={c} seats={seats} onClose={() => setSheet(null)} />}
        </BottomSheet>
      )}
      <LeaveConversationSheet
        conversation={c}
        open={sheet === "leave"}
        onClose={() => setSheet(null)}
        onLeft={() => router.replace(routes.messages())}
      />
    </>
  );
}

const SHARED_LABEL: Record<SharedAttachmentType, { title: string; empty: string; tab: "images" | "places" }> = {
  PLACE: { title: "공유한 장소", empty: "아직 공유한 장소가 없어요", tab: "places" },
  IMAGE: { title: "공유한 이미지", empty: "아직 공유한 이미지가 없어요", tab: "images" },
};

/** 대화방 메뉴의 공유한 장소 · 이미지: 최근 6개(3×2), 제목의 >를 누르면 모아 보기 화면 */
function SharedPreview({ id, type, onNavigate }: { id: string; type: SharedAttachmentType; onNavigate: () => void }) {
  const { data, isPending, isError } = useSharedAttachments(id, type);
  const label = SHARED_LABEL[type];
  return (
    <section className="mt-5 px-5">
      <Link
        href={routes.conversationShared(id, label.tab)}
        onClick={onNavigate}
        className="mb-2 flex items-center justify-between text-[15px] font-bold"
      >
        {label.title}
        <ChevronRight size={18} className="text-ink-faint" />
      </Link>
      {isPending ? (
        <Skeleton className="aspect-[3/2] w-full" />
      ) : isError ? (
        <p className="py-4 text-center text-[13px] text-ink-faint">불러오지 못했어요</p>
      ) : data.length === 0 ? (
        <p className="rounded-card bg-soft py-6 text-center text-[13px] text-ink-faint">{label.empty}</p>
      ) : (
        <SharedTiles messages={data.slice(0, 6)} onNavigate={onNavigate} />
      )}
    </section>
  );
}

/** 그룹 초대 폼 (멤버 누구나, 팔로잉 · 사람 검색에서 고름). 대화방 메뉴와 채팅방 설정에서 씁니다 */
export function InviteForm({ g, seats, onClose }: { g: Conversation; seats: number; onClose: () => void }) {
  const [picked, setPicked] = useState<PickedUser[]>([]);
  const invite = useInviteMembers(g.id);
  const toast = useToast();
  return (
    <div>
      <UsernamePicker
        picked={picked}
        onChange={setPicked}
        me={g.members.find((m) => m.isMe)?.username}
        members={g.members.filter((m) => !m.isMe).map((m) => m.username)}
        seats={seats}
      />
      {/* 팔로잉 목록이 길어도 버튼 · 오류가 보이게 시트 아래에 붙임 (시트 본문 전체가 스크롤되는 영역이라 sticky) */}
      <div className="sticky bottom-0 -mx-5 -mb-4 mt-2 border-t border-line bg-bg px-5 pt-3 pb-[calc(12px+env(safe-area-inset-bottom))]">
        {invite.isError && <Notice tone="danger" className="mb-2">{errorMessage(invite.error)}</Notice>}
        <Button
          block
          disabled={!picked.length}
          loading={invite.isPending}
          onClick={() =>
            invite.mutate(
              picked.map((p) => p.username),
              {
                onSuccess: () => {
                  toast({ message: `${picked.length}명을 초대했어요` });
                  onClose();
                },
              },
            )
          }
        >
          {picked.length ? `${picked.length}명 초대` : "초대할 사람을 골라 주세요"}
        </Button>
      </div>
    </div>
  );
}

/**
 * 나가기 확인 창. 1:1은 나가면 지금까지의 대화를 다시 볼 수 없고(다시 열리면 그 뒤 메시지만 보임),
 * 그룹은 다시 초대받으면 이전 대화도 봅니다(backend 그룹 · 1:1 규칙).
 */
export function LeaveConversationSheet({
  conversation: c,
  open,
  onClose,
  onLeft,
}: {
  conversation: Conversation;
  open: boolean;
  onClose: () => void;
  onLeft: () => void;
}) {
  const leave = useLeaveConversation(c.id);
  const toast = useToast();
  const isGroup = c.type === "GROUP";
  return (
    <BottomSheet open={open} onClose={onClose} title="채팅방을 나갈까요?">
      <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
        <p className="text-[14px] leading-relaxed text-ink-sub">
          {isGroup
            ? "나가면 이 채팅방이 내 목록에서 사라져요. 다시 초대받으면 이전 대화도 다시 볼 수 있어요."
            : "나가면 이 대화가 내 목록에서 사라지고, 지금까지의 대화는 다시 볼 수 없어요. 상대가 새 메시지를 보내면 대화방이 다시 열려요."}
        </p>
        {leave.isError && <Notice tone="danger" className="mt-3">{errorMessage(leave.error)}</Notice>}
        <div className="mt-5 grid grid-cols-2 gap-2">
          <Button variant="outline" block onClick={onClose}>
            취소
          </Button>
          <Button
            variant="danger"
            block
            loading={leave.isPending}
            onClick={() =>
              leave.mutate(undefined, {
                onSuccess: () => {
                  toast({ message: isGroup ? `‘${conversationName(c)}’에서 나왔어요` : "채팅방에서 나왔어요" });
                  onLeft();
                },
              })
            }
          >
            나가기
          </Button>
        </div>
      </div>
    </BottomSheet>
  );
}
