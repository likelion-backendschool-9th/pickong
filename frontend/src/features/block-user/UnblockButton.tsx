"use client";

import { useState } from "react";
import { Button } from "@/shared/ui/Button";
import { UnblockUserSheet } from "./UnblockUserSheet";

/**
 * 차단 해제 버튼 (#256). 내가 차단한 회원의 프로필과 1:1 대화방에서 씁니다. 누르면 확인 창을 띄우고, 거기서 해제합니다.
 * 해제하면 프로필은 게시물 · 팔로우 · 메시지가 돌아오고, 1:1은 입력창이 돌아옵니다. 차단 중에 주고받은 메시지는 계속 숨겨집니다.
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
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button variant="secondary" size={size} block={block} className={className} onClick={() => setOpen(true)}>
        차단 해제
      </Button>
      <UnblockUserSheet username={username} open={open} onClose={() => setOpen(false)} />
    </>
  );
}
