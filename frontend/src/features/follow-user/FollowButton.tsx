"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Check } from "lucide-react";
import { useState } from "react";
import { userApi, userKeys, type User } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { useToast } from "@/shared/ui/Toast";
import { isAlreadyInState, withFollowing } from "./followState";

/**
 * 팔로우 버튼 (#234)
 * [팔로우] → 누르면 바로 [✓ 팔로잉]. [✓ 팔로잉]을 누르면 "팔로우를 취소할까요?" 확인 뒤 취소 (실수로 끊지 않게)
 * 백엔드는 본문 없이 201 · 204만 줌 → 1. 버튼 · 팔로워 수를 먼저 바꿈 → 2. 실패하면 되돌리고 알림 → 3. 끝나면 다시 불러옴
 */
export function FollowButton({ user, size = "sm", block }: { user: User; size?: "sm" | "md" | "lg"; block?: boolean }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [confirmOpen, setConfirmOpen] = useState(false);
  const detailKey = userKeys.detail(user.username);

  const toggle = useMutation({
    // 이미 원하는 상태(다른 기기에서 먼저 바꿈 등)면 오류가 아니라 성공으로 봄
    mutationFn: async (following: boolean) => {
      try {
        await (following ? userApi.follow(user.username) : userApi.unfollow(user.username));
      } catch (error) {
        if (!isAlreadyInState(error, following)) throw error;
      }
    },
    onMutate: async (following) => {
      await qc.cancelQueries({ queryKey: detailKey });
      const previous = qc.getQueryData<User>(detailKey);
      if (previous) qc.setQueryData(detailKey, withFollowing(previous, following));
      return { previous };
    },
    onError: (error, _following, context) => {
      if (context?.previous) qc.setQueryData(detailKey, context.previous);
      toast({ message: errorMessage(error) });
    },
    onSettled: () => {
      qc.invalidateQueries({ queryKey: userKeys.all });
      qc.invalidateQueries({ queryKey: ["posts", "feed"] });
      // 검색 화면은 자기 캐시(["search", 종류, 검색어])의 사용자를 버튼에 넘겨서, 다시 불러오지 않으면 끝난 뒤 예전 상태로 돌아감 (#273)
      // 키는 app/(main)/(sub)/search/_api/searchApi.ts에서 정의함. feature는 app을 import할 수 없어 문자열로 씀: 그쪽 키를 바꾸면 여기도 같이 고쳐야 됨
      qc.invalidateQueries({ queryKey: ["search"] });
    },
  });

  if (user.isMe) return null;
  // 목록 화면처럼 캐시가 다른 곳에서도 누르는 즉시 바뀌어 보이게, 처리 중에는 보낸 값을 보여 줌
  const following = toggle.isPending ? toggle.variables : user.isFollowing;

  return (
    <>
      <Button
        size={size}
        block={block}
        variant={following ? "outline" : "primary"}
        loading={toggle.isPending}
        onClick={() => (following ? setConfirmOpen(true) : toggle.mutate(true))}
        aria-pressed={following}
      >
        {following ? (
          <>
            <Check size={14} aria-hidden /> 팔로잉
          </>
        ) : (
          "팔로우"
        )}
      </Button>
      <BottomSheet
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title={`${user.username}님 팔로우를 취소할까요?`}
        description="취소해도 상대에게 알림은 가지 않아요."
        footer={
          <div className="grid grid-cols-2 gap-2">
            <Button variant="outline" block onClick={() => setConfirmOpen(false)}>
              닫기
            </Button>
            <Button
              variant="danger"
              block
              onClick={() => {
                setConfirmOpen(false);
                toggle.mutate(false);
              }}
            >
              팔로우 취소
            </Button>
          </div>
        }
      >
        {null}
      </BottomSheet>
    </>
  );
}
