import { useInfiniteQuery, useMutation, useQuery, useQueryClient, type InfiniteData, type QueryClient } from "@tanstack/react-query";
import type { Post, PostComment } from "../model";
import { removeComment } from "../commentUtils";
import { postApi, type CommentSort, type FeedTab } from "./postApi";

export const postKeys = {
  all: ["posts"] as const,
  feed: (tab: FeedTab, region?: string) => [...postKeys.all, "feed", tab, region ?? ""] as const,
  feedPlaces: (tab: FeedTab, region?: string) => [...postKeys.all, "feed-places", tab, region ?? ""] as const,
  detail: (id: string) => [...postKeys.all, "detail", id] as const,
  byUser: (username: string) => [...postKeys.all, "user", username] as const,
  placesByUser: (username: string) => [...postKeys.all, "user-places", username] as const,
  /** 정렬을 빼면 그 게시물의 모든 정렬 캐시를 가리킴 (작성 · 수정 · 삭제 후 함께 고칠 때) */
  comments: (id: string, sort?: CommentSort) =>
    sort ? ([...postKeys.all, "comments", id, sort] as const) : ([...postKeys.all, "comments", id] as const),
};

export const useFeed = (tab: FeedTab, region?: string) =>
  useInfiniteQuery({
    queryKey: postKeys.feed(tab, region),
    // pageParam: 이전 페이지의 nextCursor. 첫 요청은 undefined
    queryFn: ({ pageParam }) => postApi.feed(tab, pageParam, region),
    initialPageParam: undefined as number | undefined,
    // 마지막 페이지의 nextCursor가 null이면 undefined 반환 → 더 이상 fetchNextPage 안 함
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  });
/** 피드 지도의 장소: 피드 탭과 같은 기준의 게시물에 연결된 장소 */
export const useFeedPlaces = (tab: FeedTab, region?: string) =>
  useQuery({ queryKey: postKeys.feedPlaces(tab, region), queryFn: () => postApi.feedPlaces(tab, region) });
export const usePost = (id: string) => useQuery({ queryKey: postKeys.detail(id), queryFn: () => postApi.get(id) });
/** 프로필 게시물 탭 · 방문 기록 (무한 스크롤). 캐시 모양이 useFeed와 같아 patchPostInCache가 좋아요 · 북마크를 그대로 반영함 */
export const useUserPosts = (username: string) =>
  useInfiniteQuery({
    queryKey: postKeys.byUser(username),
    queryFn: ({ pageParam }) => postApi.byUser(username, pageParam),
    initialPageParam: undefined as number | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  });
/** 방문 지도: 이 사용자의 게시물에 연결된 장소 (게시물을 올리면 postKeys.all 무효화로 함께 갱신) */
export const useUserPlaces = (username: string) =>
  useQuery({ queryKey: postKeys.placesByUser(username), queryFn: () => postApi.placesByUser(username) });
export const useComments = (id: string, enabled = true, sort: CommentSort = "oldest") =>
  useQuery({ queryKey: postKeys.comments(id, sort), queryFn: () => postApi.comments(id, sort), enabled });

/** 이 게시물의 정렬별 댓글 캐시를 모두 고침. 정렬은 캐시 키의 마지막 값 */
function updateCommentCaches(qc: QueryClient, postId: string, update: (prev: PostComment[], sort: CommentSort) => PostComment[]) {
  for (const [key, data] of qc.getQueriesData<PostComment[]>({ queryKey: postKeys.comments(postId) })) {
    if (!data) continue;
    qc.setQueryData(key, update(data, key[key.length - 1] as CommentSort));
  }
}

/**
 * 캐시에 있는 같은 게시물을 모두 갱신합니다.
 * 목록을 다시 불러오지 않으므로 피드 스크롤 위치와 보고 있던 사진 번호가 그대로 유지됩니다.
 *
 * useFeed는 useInfiniteQuery라 캐시가 { pages: [{items:[...]}, ...] } 구조임.
 * 단건 조회(usePost)는 Post 단일 객체 구조.
 * 두 형태 모두 처리함.
 */
export function patchPostInCache(qc: QueryClient, id: string, patch: (post: Post) => Post) {
  // 1. 무한 스크롤 피드 캐시: { pages: [{ items: Post[], nextCursor }, ...], pageParams: [...] }
  qc.setQueriesData<InfiniteData<{ items: Post[]; nextCursor: number | null }>>(
    { queryKey: postKeys.all },
    (data) => {
      if (!data || !("pages" in data)) return data;
      return {
        ...data,
        pages: data.pages.map((page) => ({
          ...page,
          items: page.items.map((p) => (p.id === id ? patch(p) : p)),
        })),
      };
    },
  );

  // 2. Post[] 목록 캐시 (useUserPosts 등) — 프로필 탭에서도 좋아요·북마크 반영
  qc.setQueriesData<Post[]>({ queryKey: postKeys.all }, (data) => {
    if (!Array.isArray(data)) return data;
    return data.map((p) => (p.id === id ? patch(p) : p));
  });

  // 3. 단건 조회 캐시 (usePost)
  qc.setQueriesData<Post>({ queryKey: postKeys.detail(id) }, (data) => {
    if (!data) return data;
    return patch(data);
  });
}

export function useCreatePost() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: postApi.create,
    onSuccess: () => qc.invalidateQueries({ queryKey: postKeys.all }),
  });
}

export function useAddComment(postId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { content: string; parentId: string | null }) => postApi.addComment(postId, input),
    onSuccess: (comment) => {
      // 최신순 캐시의 새 최상위 댓글은 맨 앞, 그 밖(오래된순 · 답글)은 맨 뒤. 화면은 답글을 부모 밑에 다시 모음
      updateCommentCaches(qc, postId, (prev, sort) =>
        sort === "newest" && !comment.parentId ? [comment, ...prev] : [...prev, comment],
      );
      patchPostInCache(qc, postId, (p) => ({ ...p, commentCount: p.commentCount + 1 }));
    },
  });
}

export function useUpdateComment(postId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ commentId, content }: { commentId: string; content: string }) =>
      postApi.updateComment(postId, commentId, content),
    onSuccess: (updated) => {
      updateCommentCaches(qc, postId, (prev) => prev.map((c) => (c.id === updated.id ? updated : c)));
    },
  });
}

export function useDeleteComment(postId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (commentId: string) => postApi.deleteComment(postId, commentId),
    onSuccess: (_, commentId) => {
      // 화면에서 바로 지운 뒤(정렬별 캐시 모두) 서버 기준으로 다시 불러옴
      // 다시 불러와야 '삭제된 원댓글'의 마지막 답글을 지웠을 때 원댓글도 사라짐 (PR #224 리뷰)
      let removedCount = 0;
      updateCommentCaches(qc, postId, (prev) => {
        const result = removeComment(prev, commentId);
        removedCount = Math.max(removedCount, result.removedCount);
        return result.next;
      });
      patchPostInCache(qc, postId, (p) => ({ ...p, commentCount: Math.max(0, p.commentCount - removedCount) }));
      qc.invalidateQueries({ queryKey: postKeys.comments(postId) });
    },
  });
}
