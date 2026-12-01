"use client";

import { useState } from "react";
import { Button } from "@/shared/ui/Button";
import { UnblockUserSheet } from "./UnblockUserSheet";

/**
 * 차단 해제 버튼 (#179 · #256). 내가 차단한 회원의 프로필(팔로우 · 메시지 대신)과 1:1 대화방(입력창 대신)에서 씁니다.
 * 바로 해제하지 않고 확인 창(UnblockUserSheet)을 띄웁니다. 차단 중에 주고받은 메시지는 해제해도 계속 숨겨집니다.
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
      <Button variant="outline" size={size} block={block} className={className} onClick={() => setOpen(true)}>
        차단 해제
      </Button>
      <UnblockUserSheet username={username} open={open} onClose={() => setOpen(false)} />
    </>
  );
}
