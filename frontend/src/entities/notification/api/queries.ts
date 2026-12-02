import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { withAllRead, withRead } from "./cache";
import { notificationKeys } from "./keys";
import { notificationApi } from "./notificationApi";

export { notificationKeys };

/*
 * 새 알림은 실시간 소식(./realtime)을 받으면 다시 불러옵니다. 끊긴 동안 놓친 것은 다시 연결 · 탭 복귀 때 보충합니다.
 */

/** 알림 목록 (최근 순, 20개씩 무한 스크롤) */
export const useNotifications = () =>
  useInfiniteQuery({
    queryKey: notificationKeys.list(),
    queryFn: ({ pageParam }) => notificationApi.list(pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  });

/** 안 읽은 알림 수 (종 아이콘 점). 목록과 같은 기준으로 서버가 셉니다 */
export const useUnreadNotificationCount = () =>
  useQuery({ queryKey: notificationKeys.unread(), queryFn: notificationApi.unreadCount }).data ?? 0;

/** 알림 하나 읽음. 목록을 먼저 바꾸고, 끝나면 안 읽은 수를 다시 불러옵니다(실패하면 목록도 다시). */
export function useMarkNotificationRead() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: notificationApi.markRead,
    onMutate: (id) => {
      qc.setQueryData(notificationKeys.list(), (data: Parameters<typeof withRead>[0]) => withRead(data, id));
    },
    onError: () => qc.invalidateQueries({ queryKey: notificationKeys.list() }),
    onSettled: () => qc.invalidateQueries({ queryKey: notificationKeys.unread() }),
  });
}

/** 모두 읽음. 목록 · 점을 먼저 바꾸고, 끝나면 다시 불러옵니다. */
export function useMarkAllNotificationsRead() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: notificationApi.markAllRead,
    onMutate: async () => {
      await qc.cancelQueries({ queryKey: notificationKeys.all });
      qc.setQueryData(notificationKeys.list(), withAllRead);
      qc.setQueryData(notificationKeys.unread(), 0);
    },
    onSettled: () => qc.invalidateQueries({ queryKey: notificationKeys.all }),
  });
}
