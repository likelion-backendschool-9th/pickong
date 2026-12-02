import { toPlace } from "@/entities/place";
import type { FeedPlace, Post, PostAuthor, PostComment } from "../model";
import type { CommentDto, FeedPlaceDto, PostAuthorDto, PostDto } from "./dto";

export const toPostAuthor = (dto: PostAuthorDto): PostAuthor => ({
  id: dto.id,
  username: dto.username,
  nickname: dto.nickname,
  profileImageUrl: dto.profileImageUrl,
  region: dto.region ?? "",
});

/**
 * 목록 한 줄 미리보기 글 (#308, 백엔드 채팅 카드 · 관리자 목록과 같은 규칙)
 * 1. 게시물 본문 → 2. 없으면 항목 순서상 첫 사진 본문 · 포스트잇 글 → 3. 둘 다 없으면 빈 문자열
 */
export function previewTextOf(content: string | null, items: PostDto["items"]): string {
  if (content?.trim()) return content;
  const first = (items ?? []).map((i) => (i.type === "NOTE" ? i.text : i.caption)).find((t) => t?.trim());
  return first ?? "";
}

export const toPost = (dto: PostDto): Post => ({
  id: dto.id,
  author: toPostAuthor(dto.author),
  photos: dto.photos.map((p) => ({ url: p.url, placeId: p.placeId })),
  places: dto.places.map(toPlace),
  // 본문 나누기를 켜고 비워 둔 게시물은 본문이 null (#308). 화면은 첫 줄을 잘라 쓰므로 빈 문자열로 둠
  content: dto.content ?? "",
  previewText: previewTextOf(dto.content, dto.items),
  visibility: dto.visibility,
  likeCount: dto.likeCount,
  commentCount: dto.commentCount,
  isLiked: dto.isLiked,
  isBookmarked: dto.isBookmarked,
  createdAt: dto.createdAt,
});

export const toComment = (dto: CommentDto): PostComment => ({
  id: dto.id,
  postId: dto.postId,
  parentId: dto.parentId,
  author: toPostAuthor(dto.author),
  content: dto.content,
  deleted: dto.deleted,
  replyCount: dto.replyCount ?? 0,
  createdAt: dto.createdAt,
});

export const toFeedPlace = (dto: FeedPlaceDto): FeedPlace => ({
  place: toPlace(dto.place),
  postIds: dto.postIds,
  postCount: dto.postCount,
});
