import { useMutation, useQueryClient } from "@tanstack/react-query";
import { conversationKeys } from "@/entities/conversation";
import { http } from "@/shared/api/http";

/**
 * 1:1 대화방에서 차단 해제 (#256). 차단한 상대와의 대화방은 입력창 대신 이 버튼을 보여 줍니다.
 * 차단 · 해제 화면이 아직 없어 여기에만 둡니다. 다른 곳에서도 쓰게 되면 user-block 기능으로 올립니다.
 * 성공하면 대화방을 다시 읽어 blockedByMe가 false가 되고 입력창이 돌아옵니다.
 */
export function useUnblockInChat(conversationId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (username: string) => http.delete<void>(`/users/${encodeURIComponent(username)}/block`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: conversationKeys.detail(conversationId) });
      qc.invalidateQueries({ queryKey: conversationKeys.list() });
    },
  });
}
