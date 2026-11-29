import { http } from "@/shared/api/http";
import type { Visibility } from "@/shared/config/visibility";
import type { CommentDto, CommentPageDto, FeedPageDto, FeedPlaceDto, PostDto } from "./dto";
import { toComment, toFeedPlace, toPost } from "./mapper";

export type FeedTab = "following" | "recommended";

/** 최상위 댓글 정렬 (백엔드 #225). 답글은 항상 오래된순 */
export type CommentSort = "oldest" | "newest";

/** 답글 요청을 한 번에 이만큼만 보냄 (답글 있는 댓글이 많아도 요청이 몰리지 않게, PR #224 리뷰) */
const REPLY_CONCURRENCY = 5;

/** 게시물 작성 요청. 백엔드 CreateFeedRequest 계약 (사진은 업로드 · 확인을 마친 mediaId, 최대 10장) */
export interface CreatePostInput {
  content: string;
  visibility: Visibility;
  mediaFileIds: number[];
}

/** 댓글 페이지를 끝까지 따라가 모음 (nextCursor가 없을 때까지). 끝나지 않는 응답에 대비해 최대 20페이지 */
async function allPages(fetchPage: (cursor?: string) => Promise<CommentPageDto>): Promise<CommentDto[]> {
  const items: CommentDto[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < 20; page += 1) {
    const result = await fetchPage(cursor);
    items.push(...result.comments);
    if (!result.hasNext || result.nextCursor == null) break;
    cursor = String(result.nextCursor);
  }
  return items;
}

/** items를 limit개씩만 동시에 처리하고, 결과는 넘긴 순서 그대로 돌려줌 */
async function mapWithLimit<T, R>(items: T[], limit: number, task: (item: T) => Promise<R>): Promise<R[]> {
  const results: R[] = new Array(items.length);
  let next = 0;
  const worker = async () => {
    while (next < items.length) {
      const index = next++;
      results[index] = await task(items[index]);
    }
  };
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, worker));
  return results;
}

export const postApi = {
  feed: async (tab: FeedTab, cursor?: number, region?: string) => {
    // limit은 백엔드 필수 파라미터 (1~50), cursor는 이전 페이지의 nextCursor (숫자)
    const query: Record<string, string> = { tab, limit: "10" };
    if (cursor != null) query.cursor = String(cursor);
    if (region) query.region = region;
    const page = await http.get<FeedPageDto>("/feeds", { query });
    return { items: page.feeds.map(toPost), nextCursor: page.nextCursor };
  },
  feedPlaces: async (tab: FeedTab, region?: string) =>
    (await http.get<FeedPlaceDto[]>("/feeds/places", { query: region ? { tab, region } : { tab } })).map(toFeedPlace),
  get: async (id: string) => toPost(await http.get<PostDto>(`/feeds/${id}`)),
  /** 프로필 게시물 탭 · 방문 기록 (커서 페이지, 무한 스크롤). 피드 목록과 같은 { items, nextCursor } 모양 */
  byUser: async (username: string, cursor?: number) => {
    const query: Record<string, string> = { limit: "30" };
    if (cursor != null) query.cursor = String(cursor);
    const page = await http.get<FeedPageDto>(`/users/${username}/feeds`, { query });
    return { items: page.feeds.map(toPost), nextCursor: page.nextCursor };
  },
  /** 방문 지도: 이 사용자의 게시물에 연결된 장소 */
  placesByUser: async (username: string) =>
    (await http.get<FeedPlaceDto[]>(`/users/${username}/places`)).map(toFeedPlace),
  create: async (input: CreatePostInput) => toPost(await http.post<PostDto>("/feeds", input)),
  // 좋아요·북마크: 백엔드가 201/204 반환 (응답 본문 없음). UI는 optimistic update로 처리
  like: async (id: string) => http.post<void>(`/feeds/${id}/likes`),
  unlike: async (id: string) => http.delete<void>(`/feeds/${id}/likes`),
  bookmark: async (id: string) => http.post<void>(`/feeds/${id}/bookmarks`),
  unbookmark: async (id: string) => http.delete<void>(`/feeds/${id}/bookmarks`),
  /**
   * 게시물의 댓글 전체 (최상위 댓글과 답글을 평평한 배열로, 최상위 → 그 답글 순서)
   * 백엔드는 최상위 댓글 페이지와 답글 페이지를 따로 주므로, 답글이 있는 댓글만 답글을 함께 불러 합침
   * 화면은 parentId로 다시 나눠 그림 (CommentSheet). 필요할 때 답글을 불러오는 화면은 후속
   */
  comments: async (id: string, sort: CommentSort = "oldest") => {
    const roots = await allPages((cursor) =>
      http.get<CommentPageDto>(`/feeds/${id}/comments`, { query: { limit: "50", sort, cursor } }),
    );
    const withReplies = roots.filter((c) => (c.replyCount ?? 0) > 0);
    const replies = await mapWithLimit(withReplies, REPLY_CONCURRENCY, (c) =>
      allPages((cursor) => http.get<CommentPageDto>(`/feeds/${id}/comments/${c.id}/replies`, { query: { limit: "50", cursor } })),
    );
    return [...roots, ...replies.flat()].map(toComment);
  },
  addComment: async (id: string, input: { content: string; parentId: string | null }) =>
    toComment(await http.post<CommentDto>(`/feeds/${id}/comments`, input)),
  updateComment: async (postId: string, commentId: string, content: string) =>
    toComment(await http.put<CommentDto>(`/feeds/${postId}/comments/${commentId}`, { content })),
  deleteComment: async (postId: string, commentId: string) =>
    http.delete<void>(`/feeds/${postId}/comments/${commentId}`),
};
