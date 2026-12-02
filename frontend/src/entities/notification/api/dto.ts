import type { UserSummaryDto } from "@/entities/user";

/** GET /notifications 의 항목 (common_blueprint 5.16 NotificationDto) */
export interface NotificationDto {
  id: string;
  /** 모르는 종류(후속 알림)가 올 수 있어 string으로 받고 mapper에서 거릅니다 */
  type: string;
  actor: UserSummaryDto;
  postId: string | null;
  commentId: string | null;
  commentText: string | null;
  postHasPhoto: boolean;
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
