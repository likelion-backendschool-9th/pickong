import type { PlaceCategory } from "@/entities/place";
import { http } from "@/shared/api/http";
import type { Visibility } from "@/shared/config/visibility";
import type { LatLngBounds } from "@/shared/lib/geo";
import type { CommentDto, CommentPageDto, CommentThreadDto, FeedPageDto, FeedPlaceDto, PostDto } from "./dto";
import type { CommentPage } from "../commentUtils";
import type { CommentThread } from "../model";
import { toComment, toFeedPlace, toPost } from "./mapper";

export type FeedTab = "following" | "recommended";

/** 최상위 댓글 정렬 (백엔드 #225). 답글은 항상 오래된순 */
export type CommentSort = "oldest" | "newest";

/**
 * 게시물 작성 요청. 백엔드 CreateFeedRequest 계약
 * items: 사진 · 텍스트를 보여 줄 순서대로 (#308). 사진은 업로드 · 확인을 마친 mediaId + 장소 + 한마디, 텍스트는 글 + 장소
 * 장소는 항목마다 0~1개. 사진 10장 · 텍스트 10개 따로 셈
 * splitContent(본문 나누기): 끄면 content 필수 · 한마디는 null, 켜면 content · 한마디 선택(글이 하나는 있어야 함)
 */
export type CreatePostItem =
  | { type: "PHOTO"; mediaFileId: number; placeId: string | null; caption: string | null }
  | { type: "NOTE"; placeId: string | null; text: string };

export interface CreatePostInput {
  content: string | null;
  visibility: Visibility;
  splitContent?: boolean;
  items?: CreatePostItem[];
}



/** 댓글 · 답글을 한 번에 불러오는 수 (백엔드 limit 1~50) */
const COMMENT_PAGE_SIZE = 20;

const toCommentPage = (page: CommentPageDto): CommentPage => ({
  items: page.comments.map(toComment),
  nextCursor: page.hasNext && page.nextCursor != null ? String(page.nextCursor) : null,
});

export const postApi = {
  feed: async (tab: FeedTab, cursor?: string, region?: string) => {
    // limit은 백엔드 필수 파라미터 (1~50), cursor는 이전 페이지의 nextCursor 문자열 그대로 (#200)
    const query: Record<string, string> = { tab, limit: "10" };
    if (cursor != null) query.cursor = cursor;
    if (region) query.region = region;
    const page = await http.get<FeedPageDto>("/feeds", { query });
    return { items: page.feeds.map(toPost), nextCursor: page.nextCursor };
  },
  feedPlaces: async (tab: FeedTab, region?: string) =>
    (await http.get<FeedPlaceDto[]>("/feeds/places", { query: region ? { tab, region } : { tab } })).map(toFeedPlace),
  /**
   * 지도 범위 게시물 장소 (#300, 지도탭 표시 범위의 '게시물 장소'): 내가 볼 수 있는 모든 게시물에 올라간 장소 중 화면 범위 안의 것.
   * 같은 장소는 한 번만, 그 장소가 올라간 게시물 id와 함께. 피드 지도(feedPlaces)와 같은 모양입니다.
   */
  feedPlacesInBounds: async (b: LatLngBounds, category: PlaceCategory | null, signal?: AbortSignal) =>
    (
      await http.get<FeedPlaceDto[]>("/feeds/places/in-bounds", {
        query: { bbox: [b.west, b.south, b.east, b.north].join(","), ...(category && { category }) },
        signal,
      })
    ).map(toFeedPlace),
  get: async (id: string) => toPost(await http.get<PostDto>(`/feeds/${id}`)),
  /** 게시물 검색 (본문 · 텍스트 항목 · 사진 한마디 · 장소 이름, 최신순 최대 50개, common 5.20). 항목은 피드 목록과 같은 모양입니다. */
  search: async (q: string, signal?: AbortSignal) =>
    (await http.get<{ items: PostDto[] }>("/search", { query: { q, type: "post" }, signal })).items.map(toPost),
  /** 프로필 게시물 탭 · 방문 기록 (커서 페이지, 무한 스크롤). 피드 목록과 같은 { items, nextCursor } 모양 */
  byUser: async (username: string, cursor?: string) => {
    const query: Record<string, string> = { limit: "30" };
    if (cursor != null) query.cursor = cursor;
    const page = await http.get<FeedPageDto>(`/users/${username}/feeds`, { query });
    return { items: page.feeds.map(toPost), nextCursor: page.nextCursor };
  },
  /** 내 프로필 북마크 탭 (#420): 북마크한 시각 최신순. 지금 볼 수 없는 글은 서버가 뺌 */
  bookmarked: async (cursor?: string) => {
    const query: Record<string, string> = { limit: "30" };
    if (cursor != null) query.cursor = cursor;
    const page = await http.get<FeedPageDto>("/me/bookmarked-feeds", { query });
    return { items: page.feeds.map(toPost), nextCursor: page.nextCursor };
  },
  /** 방문 지도: 이 사용자의 게시물에 연결된 장소 */
  placesByUser: async (username: string) =>
    (await http.get<FeedPlaceDto[]>(`/users/${username}/places`)).map(toFeedPlace),
  create: async (input: CreatePostInput) => toPost(await http.post<PostDto>("/feeds", input)),
  /** 게시물 수정 (#327). 작성과 같은 본문을 통째로 다시 보냄. 원래 사진은 mediaFileId로(다시 올리지 않음). 남의 글 403, 없는 글 404 */
  update: async (id: string, input: CreatePostInput) => toPost(await http.put<PostDto>(`/feeds/${id}`, input)),
  /** 게시물 삭제 (#327). 본인 글만, 204(본문 없음). 남의 글 403, 볼 수 없거나 없는 글 404. 하드 삭제라 댓글 · 반응도 같이 지워짐 */
  remove: async (id: string) => http.delete<void>(`/feeds/${id}`),
  // 좋아요·북마크: 백엔드가 201/204 반환 (응답 본문 없음). UI는 optimistic update로 처리
  like: async (id: string) => http.post<void>(`/feeds/${id}/likes`),
  unlike: async (id: string) => http.delete<void>(`/feeds/${id}/likes`),
  bookmark: async (id: string) => http.post<void>(`/feeds/${id}/bookmarks`),
  unbookmark: async (id: string) => http.delete<void>(`/feeds/${id}/bookmarks`),
  /**
   * 최상위 댓글 한 페이지 (#233). 백엔드 CommentPageResponse: comments, nextCursor(숫자), hasNext
   * 답글은 "답글 N개 보기"를 누를 때 replyPage로 따로 불러옴
   */
  commentPage: async (id: string, sort: CommentSort, cursor?: string): Promise<CommentPage> => {
    const page = await http.get<CommentPageDto>(`/feeds/${id}/comments`, { query: { limit: COMMENT_PAGE_SIZE, sort, cursor } });
    return toCommentPage(page);
  },
  /** 한 댓글의 답글 한 페이지 (오래된순) */
  replyPage: async (id: string, commentId: string, cursor?: string): Promise<CommentPage> => {
    const page = await http.get<CommentPageDto>(`/feeds/${id}/comments/${commentId}/replies`, {
      query: { limit: COMMENT_PAGE_SIZE, cursor },
    });
    return toCommentPage(page);
  },
  /** 댓글 하나 (#319). 답글이면 원래 댓글과 함께. 볼 수 없으면 404 COMMENT_NOT_FOUND */
  commentThread: async (id: string, commentId: string): Promise<CommentThread> => {
    const dto = await http.get<CommentThreadDto>(`/feeds/${id}/comments/${encodeURIComponent(commentId)}`);
    return { comment: toComment(dto.comment), reply: dto.reply ? toComment(dto.reply) : null };
  },
  addComment: async (id: string, input: { content: string; parentId: string | null }) =>
    toComment(await http.post<CommentDto>(`/feeds/${id}/comments`, input)),
  updateComment: async (postId: string, commentId: string, content: string) =>
    toComment(await http.put<CommentDto>(`/feeds/${postId}/comments/${commentId}`, { content })),
  deleteComment: async (postId: string, commentId: string) =>
    http.delete<void>(`/feeds/${postId}/comments/${commentId}`),
};
