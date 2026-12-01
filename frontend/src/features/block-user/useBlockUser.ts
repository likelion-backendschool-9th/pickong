import { useMutation, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { conversationKeys } from "@/entities/conversation";
import { postKeys } from "@/entities/post";
import { userApi, userKeys } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";

/**
 * 차단 · 해제 뒤 다시 불러올 것: 그 회원의 프로필(isBlocked · 팔로우), 내 정보(팔로잉 수),
 * 대화(1:1 입력창 · 그룹에서 숨기는 글), 게시물 목록 · 상세(차단 사이인 회원의 글 · 댓글은 빠짐)
 */
function refreshAfterBlockChange(qc: QueryClient, username: string) {
  qc.invalidateQueries({ queryKey: userKeys.detail(username) });
  qc.invalidateQueries({ queryKey: userKeys.me() });
  qc.invalidateQueries({ queryKey: conversationKeys.all });
  qc.invalidateQueries({ queryKey: postKeys.all });
}

/** 이미 원하는 상태(다른 기기에서 먼저 바꿈)면 오류가 아니라 성공으로 봅니다. 팔로우 버튼과 같은 방식 */
const isAlready = (error: unknown, code: "ALREADY_BLOCKED" | "BLOCK_NOT_FOUND") =>
  error instanceof ApiError && error.code === code;

/** 차단 (#256). 서로의 팔로우가 끊기고, 상대에게는 차단 사실을 알리지 않습니다. */
export function useBlockUser(username: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      try {
        await userApi.block(username);
      } catch (error) {
        if (!isAlready(error, "ALREADY_BLOCKED")) throw error;
      }
    },
    onSuccess: () => refreshAfterBlockChange(qc, username),
  });
}

/** 차단 해제 (#256). 끊었던 팔로우는 되살리지 않습니다. */
export function useUnblockUser(username: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      try {
        await userApi.unblock(username);
      } catch (error) {
        if (!isAlready(error, "BLOCK_NOT_FOUND")) throw error;
      }
    },
    onSuccess: () => refreshAfterBlockChange(qc, username),
  });
}
