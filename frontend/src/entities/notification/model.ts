import type { UserSummary } from "@/entities/user";

/** 앱 안 알림 종류 (common_blueprint 5.16). 일정 · 구매 · 크리에이터 알림은 후속입니다. */
export const NOTIFICATION_TYPES = ["FOLLOW", "FEED_LIKE", "COMMENT", "COMMENT_REPLY", "COMMENT_LIKE"] as const;
export type NotificationType = (typeof NOTIFICATION_TYPES)[number];

export const isNotificationType = (type: string): type is NotificationType =>
  (NOTIFICATION_TYPES as readonly string[]).includes(type);

/** 알림 하나. 문구와 이동 경로는 화면이 type으로 만듭니다(서버는 문구를 저장하지 않음). */
export interface AppNotification {
  id: string;
  type: NotificationType;
  /** 한 사람 */
  actor: UserSummary;
  /** 대상 게시물 공개 id. 팔로우는 null */
  postId: string | null;
  /** 새 댓글 · 답글, 또는 좋아요를 받은 내 댓글. 댓글 알림이 아니면 null */
  commentId: string | null;
  /** 댓글 본문의 첫 줄 (100자까지) */
  commentText: string | null;
  /** 게시물 대표 사진 주소. 사진이 없거나 게시물 알림이 아니면 null */
  postImageUrl: string | null;
  read: boolean;
  createdAt: string;
}

export interface NotificationPage {
  items: AppNotification[];
  nextCursor: string | null;
}
