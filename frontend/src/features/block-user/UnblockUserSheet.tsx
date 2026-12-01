"use client";

import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { useToast } from "@/shared/ui/Toast";
import { useUnblockUser } from "./useBlockUser";

/** 차단을 해제하면 생기는 일. 서버 규칙(common 5.14 · backend social 차단)과 맞춰 둡니다 */
const UNBLOCK_EFFECTS = [
  "상대가 내 프로필과 게시물을 다시 볼 수 있고, 서로의 게시물 · 댓글도 다시 보여요.",
  "끊긴 팔로우는 돌아오지 않아요. 필요하면 다시 팔로우해 주세요.",
  "메시지를 다시 주고받을 수 있어요. 차단 중에 주고받은 메시지는 해제해도 계속 보이지 않아요.",
  "상대에게 차단을 해제했다는 알림은 가지 않아요.",
];

/** 차단 해제 확인 창 (#256). 프로필의 ⋯ 메뉴 · 차단 해제 버튼에서 엽니다. */
export function UnblockUserSheet({ username, open, onClose }: { username: string; open: boolean; onClose: () => void }) {
  const toast = useToast();
  const unblock = useUnblockUser(username);

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title={`${username}님의 차단을 해제하시겠습니까?`}
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block onClick={onClose}>
            취소
          </Button>
          <Button
            variant="primary"
            block
            loading={unblock.isPending}
            onClick={() =>
              unblock.mutate(undefined, {
                onSuccess: () => {
                  onClose();
                  toast({ message: `${username}님 차단을 해제했어요` });
                },
                onError: (error) => toast({ message: errorMessage(error) }),
              })
            }
          >
            차단 해제
          </Button>
        </div>
      }
    >
      <ul className="space-y-1.5 pb-1 text-[12px] leading-relaxed text-ink-sub">
        {UNBLOCK_EFFECTS.map((text) => (
          <li key={text} className="flex gap-1.5">
            <span aria-hidden>·</span>
            <span>{text}</span>
          </li>
        ))}
      </ul>
    </BottomSheet>
  );
}
