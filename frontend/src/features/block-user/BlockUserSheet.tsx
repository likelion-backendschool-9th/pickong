"use client";

import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { useBlockUser } from "./useBlockUser";

/** 차단하면 생기는 일. 서버 규칙(common 5.14 · backend social 차단)과 맞춰 둡니다 */
const BLOCK_EFFECTS = [
  "서로의 팔로우가 끊기고, 차단을 해제하기 전까지 다시 팔로우할 수 없어요.",
  "상대는 내 프로필을 볼 수 없고, 서로의 게시물 · 컬렉션 · 댓글이 보이지 않아요.",
  "1:1 메시지를 주고받을 수 없어요. 상대가 보낸 메시지는 나에게 전달되지 않고, 차단을 해제해도 보이지 않아요.",
  "함께 있는 그룹 채팅에서는 차단 중에 서로 보낸 메시지가 보이지 않고, 차단을 해제해도 계속 보이지 않아요.",
  "상대에게 차단했다는 알림은 가지 않아요.",
  "차단은 상대 프로필에서 언제든 해제할 수 있어요.",
];

/** 차단 확인 창 (#256). 프로필의 ⋯ 메뉴에서 엽니다. */
export function BlockUserSheet({ username, open, onClose }: { username: string; open: boolean; onClose: () => void }) {
  const toggle = useBlockUser(username);

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title={`${username}님을 정말 차단하시겠습니까?`}
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block onClick={onClose}>
            취소
          </Button>
          <Button
            variant="danger"
            block
            onClick={() => {
              // 화면을 먼저 바꾸고 결과는 알림으로 알려 줌 (useBlockUser)
              onClose();
              toggle.mutate(true);
            }}
          >
            차단하기
          </Button>
        </div>
      }
    >
      <ul className="space-y-1.5 pb-1 text-[12px] leading-relaxed text-ink-sub">
        {BLOCK_EFFECTS.map((text) => (
          <li key={text} className="flex gap-1.5">
            <span aria-hidden>·</span>
            <span>{text}</span>
          </li>
        ))}
      </ul>
    </BottomSheet>
  );
}
