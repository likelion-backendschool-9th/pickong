import { http } from "@/shared/api/http";
import type { NotificationPageDto } from "./dto";
import { toNotificationPage } from "./mapper";

/** 한 번에 불러오는 알림 수 (서버 최대 50) */
export const NOTIFICATION_PAGE_SIZE = 20;

/** 앱 안 알림 HTTP API (common_blueprint 5.16) */
export const notificationApi = {
  /** 최근 순. cursor는 이전 페이지의 nextCursor */
  list: async (cursor?: string) =>
    toNotificationPage(
      await http.get<NotificationPageDto>("/notifications", { query: { cursor, size: NOTIFICATION_PAGE_SIZE } }),
    ),
  unreadCount: async () => (await http.get<{ count: number }>("/notifications/unread-count")).count,
  /** 이미 읽었어도 204 */
  markRead: (id: string) => http.patch<void>(`/notifications/${encodeURIComponent(id)}/read`),
  markAllRead: () => http.post<void>("/notifications/read-all"),
};
