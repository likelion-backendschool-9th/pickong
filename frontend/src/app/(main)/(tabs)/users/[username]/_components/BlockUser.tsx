"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Ban } from "lucide-react";
import { useState } from "react";
import { userApi, userKeys, type User } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { ActionMenu } from "@/shared/ui/ActionMenu";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { useToast } from "@/shared/ui/Toast";
import { isAlreadyBlockState, withBlocked } from "../_lib/blockState";

/**
 * 차단 · 해제 요청 (#179)
 * 백엔드는 본문 없이 201 · 204만 줌 → 1. 프로필을 먼저 바꿈 → 2. 실패하면 되돌리고 알림
 * → 3. 끝나면 모든 화면 캐시를 다시 불러옴 (차단은 피드 · 댓글 · 지도 · 검색 · 컬렉션에 다 걸려서 범위를 좁히지 않음)
 */
function useBlockUser(user: User) {
  const qc = useQueryClient();
  const toast = useToast();
  const detailKey = userKeys.detail(user.username);

  return useMutation({
    // 이미 원하는 상태(다른 기기에서 먼저 바꿈 등)면 오류가 아니라 성공으로 봄
    mutationFn: async (blocking: boolean) => {
      try {
        await (blocking ? userApi.block(user.username) : userApi.unblock(user.username));
      } catch (error) {
        if (!isAlreadyBlockState(error, blocking)) throw error;
      }
    },
    onMutate: async (blocking) => {
      await qc.cancelQueries({ queryKey: detailKey });
      const previous = qc.getQueryData<User>(detailKey);
      if (previous) qc.setQueryData(detailKey, withBlocked(previous, blocking));
      return { previous };
    },
    onSuccess: (_data, blocking) => {
      toast({ message: blocking ? `${user.username}님을 차단했어요` : `${user.username}님 차단을 해제했어요` });
    },
    onError: (error, _blocking, context) => {
      if (context?.previous) qc.setQueryData(detailKey, context.previous);
      toast({ message: errorMessage(error) });
    },
    onSettled: () => qc.invalidateQueries(),
  });
}

/** 다른 회원 프로필 상단의 ⋯ 메뉴. [차단하기]는 확인 창을 거침, 이미 차단했으면 [차단 해제] */
export function BlockMenu({ user }: { user: User }) {
  const toggle = useBlockUser(user);
  const [confirmOpen, setConfirmOpen] = useState(false);
  if (user.isMe) return null;

  return (
    <>
      <ActionMenu
        label="프로필 더 보기"
        items={[
          user.isBlocked
            ? { label: "차단 해제", icon: <Ban size={16} />, onSelect: () => toggle.mutate(false) }
            : { label: "차단하기", icon: <Ban size={16} />, danger: true, onSelect: () => setConfirmOpen(true) },
        ]}
      />
      <BottomSheet
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title={`${user.username}님을 차단할까요?`}
        description="서로의 게시물 · 컬렉션 · 댓글이 보이지 않고 팔로우도 끊겨요. 상대에게 알림은 가지 않아요."
        footer={
          <div className="flex gap-2">
            <Button variant="outline" block onClick={() => setConfirmOpen(false)}>
              닫기
            </Button>
            <Button
              variant="danger"
              block
              onClick={() => {
                setConfirmOpen(false);
                toggle.mutate(true);
              }}
            >
              차단
            </Button>
          </div>
        }
      >
        {null}
      </BottomSheet>
    </>
  );
}

/** 내가 차단한 회원 프로필에서 팔로우 · 메시지 대신 보여 주는 버튼. 해제는 되돌리기 쉬워 확인 창 없이 바로 */
export function UnblockButton({ user }: { user: User }) {
  const toggle = useBlockUser(user);
  return (
    <Button variant="outline" size="md" block loading={toggle.isPending} onClick={() => toggle.mutate(false)}>
      차단 해제
    </Button>
  );
}
