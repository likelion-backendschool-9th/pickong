"use client";

import { Bell, BellOff, LogOut, Pencil, UserPlus } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState } from "react";
import {
  conversationName,
  useInviteMembers,
  useLeaveConversation,
  useUpdateConversation,
  type Conversation,
} from "@/entities/conversation";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { ActionMenu, type ActionMenuItem } from "@/shared/ui/ActionMenu";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { remainingSeats, type PickedUser } from "../_lib/group";
import { UsernamePicker } from "./UsernamePicker";

/**
 * 대화방 오른쪽 위 ⋯ 메뉴.
 * 1:1: 알림 끄기 · 켜기, 채팅방 나가기. 그룹: 채팅방 편집(설정 화면), 친구 초대하기, 알림 끄기 · 켜기, 채팅방 나가기.
 * 나가기 · 초대는 창을 거칩니다.
 */
export function ConversationMenu({ conversation: c }: { conversation: Conversation }) {
  const router = useRouter();
  const toast = useToast();
  const update = useUpdateConversation(c.id);
  const [sheet, setSheet] = useState<"invite" | "leave" | null>(null);
  const isGroup = c.type === "GROUP";
  const seats = remainingSeats(c.memberCount);

  const toggleMute = () =>
    update.mutate(
      { muted: !c.muted },
      {
        onSuccess: (next) => toast({ message: next.muted ? "이 채팅방 알림을 껐어요" : "이 채팅방 알림을 켰어요" }),
        onError: (error) => toast({ message: errorMessage(error) }),
      },
    );

  const items: ActionMenuItem[] = [
    ...(isGroup
      ? [
          { label: "채팅방 편집", icon: <Pencil size={16} />, onSelect: () => router.push(routes.groupChat(c.id)) },
          {
            label: "친구 초대하기",
            icon: <UserPlus size={16} />,
            onSelect: () => (seats === 0 ? toast({ message: "인원이 가득 찼어요" }) : setSheet("invite")),
          },
        ]
      : []),
    c.muted
      ? { label: "알림 켜기", icon: <Bell size={16} />, onSelect: toggleMute }
      : { label: "알림 끄기", icon: <BellOff size={16} />, onSelect: toggleMute },
    { label: "채팅방 나가기", icon: <LogOut size={16} />, danger: true, onSelect: () => setSheet("leave") },
  ];

  return (
    <>
      <ActionMenu label="채팅방 메뉴" className="mr-1" items={items} />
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

/** 그룹 초대 폼 (멤버 누구나, 아이디로). 대화방 ⋯ 메뉴와 채팅방 설정에서 씁니다 */
export function InviteForm({ g, seats, onClose }: { g: Conversation; seats: number; onClose: () => void }) {
  const [picked, setPicked] = useState<PickedUser[]>([]);
  const invite = useInviteMembers(g.id);
  const toast = useToast();
  return (
    <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
      <UsernamePicker
        picked={picked}
        onChange={setPicked}
        me={g.members.find((m) => m.isMe)?.username}
        members={g.members.filter((m) => !m.isMe).map((m) => m.username)}
        seats={seats}
      />
      {invite.isError && <Notice tone="danger" className="mt-2">{errorMessage(invite.error)}</Notice>}
      <Button
        block
        className="mt-4"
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
        {picked.length ? `${picked.length}명 초대` : "초대할 친구의 아이디를 추가해 주세요"}
      </Button>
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
