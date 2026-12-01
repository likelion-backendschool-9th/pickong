"use client";

import { Ban } from "lucide-react";
import { useState } from "react";
import type { User } from "@/entities/user";
import { BlockUserSheet, UnblockUserSheet } from "@/features/block-user";
import { ActionMenu } from "@/shared/ui/ActionMenu";

/**
 * 다른 회원 프로필 상단의 ⋯ 메뉴 (#179). [차단하기] · 이미 차단했으면 [차단 해제], 둘 다 확인 창을 거침 (#256)
 * 신고 같은 항목이 생기면 여기에 더합니다.
 */
export function BlockMenu({ user }: { user: User }) {
  const [blockOpen, setBlockOpen] = useState(false);
  const [unblockOpen, setUnblockOpen] = useState(false);
  if (user.isMe) return null;

  return (
    <>
      <ActionMenu
        label="프로필 더 보기"
        items={[
          user.isBlocked
            ? { label: "차단 해제", icon: <Ban size={16} />, onSelect: () => setUnblockOpen(true) }
            : { label: "차단하기", icon: <Ban size={16} />, danger: true, onSelect: () => setBlockOpen(true) },
        ]}
      />
      <BlockUserSheet username={user.username} open={blockOpen} onClose={() => setBlockOpen(false)} />
      <UnblockUserSheet username={user.username} open={unblockOpen} onClose={() => setUnblockOpen(false)} />
    </>
  );
}
