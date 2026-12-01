import { useMutation, useQueryClient } from "@tanstack/react-query";
import { userKeys, type User } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { useToast } from "@/shared/ui/Toast";
import { requestBlockChange } from "./blockRequest";
import { withBlocked } from "./blockState";

/**
 * 차단 · 해제 요청 (#179, 채팅방에서도 씀 #256). 요청 자체는 차단 목록 화면과 같은 requestBlockChange
 * 백엔드는 본문 없이 201 · 204만 줌 → 1. 프로필 캐시가 있으면 먼저 바꿈 → 2. 실패하면 되돌리고 알림
 * → 3. 끝나면 모든 화면 캐시를 다시 불러옴 (차단은 피드 · 댓글 · 지도 · 검색 · 컬렉션 · 대화에 다 걸려서 범위를 좁히지 않음)
 * 상대에게 차단 · 해제 사실을 알리지 않고, 해제해도 끊긴 팔로우는 되살리지 않음 (백엔드와 같음)
 */
export function useBlockUser(username: string) {
  const qc = useQueryClient();
  const toast = useToast();
  const detailKey = userKeys.detail(username);

  return useMutation({
    // 이미 원하는 상태(다른 기기에서 먼저 바꿈 등)면 오류가 아니라 성공으로 봄
    mutationFn: (blocking: boolean) => requestBlockChange(username, blocking),
    onMutate: async (blocking) => {
      await qc.cancelQueries({ queryKey: detailKey });
      const previous = qc.getQueryData<User>(detailKey);
      if (previous) qc.setQueryData(detailKey, withBlocked(previous, blocking));
      return { previous };
    },
    onSuccess: (_data, blocking) => {
      toast({ message: blocking ? `${username}님을 차단했어요` : `${username}님 차단을 해제했어요` });
    },
    onError: (error, _blocking, context) => {
      if (context?.previous) qc.setQueryData(detailKey, context.previous);
      toast({ message: errorMessage(error) });
    },
    onSettled: () => qc.invalidateQueries(),
  });
}
