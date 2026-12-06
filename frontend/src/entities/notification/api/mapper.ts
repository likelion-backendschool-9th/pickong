import { toUserSummary } from "@/entities/user";
import { API_BASE } from "@/shared/api/http";
import { isNotificationType, type AppNotification, type NotificationPage } from "../model";
import type { NotificationDto, NotificationPageDto } from "./dto";

/** 게시물 대표 사진: 서버가 302로 사진 주소에 보냅니다 (common 5.16) */
const coverUrl = (postId: string) => `${API_BASE}/feeds/${encodeURIComponent(postId)}/cover`;

/** 알림 하나. 이 화면이 모르는 종류면 null (서버에 새 종류가 먼저 생겨도 목록이 깨지지 않게) */
export const toNotification = (dto: NotificationDto): AppNotification | null => {
  if (!isNotificationType(dto.type)) return null;
  return {
    id: dto.id,
    type: dto.type,
    actor: dto.actor ? toUserSummary(dto.actor) : null,
    postId: dto.postId,
    commentId: dto.commentId,
    commentText: dto.commentText,
    postImageUrl: dto.postId && dto.postHasPhoto ? coverUrl(dto.postId) : null,
    plan: dto.plan ? { id: dto.plan.id, title: dto.plan.title, date: dto.plan.date } : null,
    read: dto.read,
    createdAt: dto.createdAt,
  };
};

export const toNotificationPage = (dto: NotificationPageDto): NotificationPage => ({
  items: dto.items.map(toNotification).filter((n): n is AppNotification => n !== null),
  nextCursor: dto.nextCursor,
});
