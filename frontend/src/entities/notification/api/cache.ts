import type { InfiniteData } from "@tanstack/react-query";
import type { NotificationPage } from "../model";

type Pages = InfiniteData<NotificationPage, string | undefined>;

/** 목록 캐시에서 알림 하나를 읽음으로 바꿉니다. 이미 읽었거나 없으면 그대로 돌려줍니다. */
export function withRead(data: Pages | undefined, id: string): Pages | undefined {
  if (!data?.pages.some((p) => p.items.some((n) => n.id === id && !n.read))) return data;
  return {
    ...data,
    pages: data.pages.map((p) => ({ ...p, items: p.items.map((n) => (n.id === id ? { ...n, read: true } : n)) })),
  };
}

/** 목록 캐시의 알림을 모두 읽음으로 바꿉니다. */
export function withAllRead(data: Pages | undefined): Pages | undefined {
  if (!data) return data;
  return { ...data, pages: data.pages.map((p) => ({ ...p, items: p.items.map((n) => (n.read ? n : { ...n, read: true })) })) };
}
