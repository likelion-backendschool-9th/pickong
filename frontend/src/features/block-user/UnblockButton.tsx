"use client";

import { errorMessage } from "@/shared/api/errors";
import { Button } from "@/shared/ui/Button";
import { useToast } from "@/shared/ui/Toast";
import { useUnblockUser } from "./useBlockUser";

/**
 * 차단 해제 버튼 (#256). 내가 차단한 회원의 프로필과 1:1 대화방에서 씁니다.
 * 성공하면 프로필은 게시물 · 팔로우 · 메시지가 돌아오고, 1:1은 입력창이 돌아오며, 그룹에서 차단 중에 숨겨졌던 글도 다시 보입니다.
 */
export function UnblockButton({
  username,
  size = "md",
  block,
  className,
}: {
  username: string;
  size?: "sm" | "md" | "lg";
  block?: boolean;
  className?: string;
}) {
  const toast = useToast();
  const unblock = useUnblockUser(username);
  return (
    <Button
      variant="secondary"
      size={size}
      block={block}
      className={className}
      disabled={unblock.isPending}
      onClick={() => unblock.mutate(undefined, { onError: (error) => toast({ message: errorMessage(error) }) })}
    >
      {unblock.isPending ? "해제하는 중" : "차단 해제"}
    </Button>
  );
}
