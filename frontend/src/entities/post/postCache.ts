import type { InfiniteData } from "@tanstack/react-query";
import type { Post } from "./model";

type FeedPages = InfiniteData<{ items: Post[]; nextCursor: unknown }>;

/**
 * 게시물 목록 캐시에서 게시물 하나를 뺌 (#327 삭제). 무한 스크롤 피드({ pages })와 Post[] 목록(프로필 등) 둘 다 처리
 * 다른 모양(단건 · 장소 묶음 등)이나 비어 있으면 그대로 돌려줌. 원래 값은 바꾸지 않음
 */
export function withoutPost<T>(data: T, id: string): T {
  if (Array.isArray(data)) {
    return (data as unknown[]).some((p) => isPost(p) && p.id === id) ? (data.filter((p) => !(isPost(p) && p.id === id)) as T) : data;
  }
  if (data && typeof data === "object" && "pages" in data) {
    const feed = data as unknown as FeedPages;
    if (!feed.pages.some((page) => page.items?.some((p) => p.id === id))) return data;
    return { ...feed, pages: feed.pages.map((page) => ({ ...page, items: page.items.filter((p) => p.id !== id) })) } as T;
  }
  return data;
}

function isPost(value: unknown): value is Post {
  return !!value && typeof value === "object" && "id" in value && "author" in value;
}
