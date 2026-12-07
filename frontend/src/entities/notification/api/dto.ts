import type { UserSummaryDto } from "@/entities/user";

/** GET /notifications 의 항목 (common_blueprint 5.16 NotificationDto) */
export interface NotificationDto {
  id: string;
  /** 모르는 종류(후속 알림)가 올 수 있어 string으로 받고 mapper에서 거릅니다 */
  type: string;
  /** 일정 알림은 null */
  actor: UserSummaryDto | null;
  postId: string | null;
  commentId: string | null;
  commentText: string | null;
  postHasPhoto: boolean;
  /** 일정 알림의 일정 { id(공개 id), title, date(YYYY-MM-DD) }. 아니면 null */
  plan: { id: string; title: string; date: string } | null;
  read: boolean;
  createdAt: string;
}

export interface NotificationPageDto {
  items: NotificationDto[];
  nextCursor: string | null;
}

/** /user/queue/notifications 이벤트. 내용은 싣지 않습니다 */
export interface NotificationEventDto {
  type: string;
}
