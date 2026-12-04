import { toPlace } from "@/entities/place";
import type { FeedPlace, Post, PostAuthor, PostComment, PostItem } from "../model";
import type { CommentDto, FeedPlaceDto, PostAuthorDto, PostDto } from "./dto";

export const toPostAuthor = <Id extends string | null>(dto: PostAuthorDto<Id>): PostAuthor<Id> => ({
  id: dto.id,
  username: dto.username,
  nickname: dto.nickname,
  profileImageUrl: dto.profileImageUrl,
  region: dto.region ?? "",
});

/**
 * 목록 한 줄 미리보기 글 (#308, 백엔드 채팅 카드 · 관리자 목록과 같은 규칙)
 * 1. 게시물 본문 → 2. 없으면 항목 순서상 첫 한마디 · 텍스트 글 → 3. 둘 다 없으면 빈 문자열
 */
export function previewTextOf(content: string | null, items: PostDto["items"]): string {
  if (content?.trim()) return content;
  const first = (items ?? []).map((i) => (i.type === "NOTE" ? i.text : i.caption)).find((t) => t?.trim());
  return first ?? "";
}

/**
 * 응답 항목 → 화면 항목 (#324). 순서 그대로, 사진 주소가 없는 사진 항목은 뺌(깨진 이미지가 되므로)
 * items가 없는 예전 응답 · mock이면 photos를 한마디 없는 사진 항목으로
 */
export function toPostItems(dto: Pick<PostDto, "items" | "photos">): PostItem[] {
  if (!dto.items) {
    return dto.photos.map((p) => ({ type: "photo", url: p.url, placeId: p.placeId, caption: null, mediaFileId: null }));
  }
  return dto.items.flatMap((i): PostItem[] => {
    if (i.type === "NOTE") return [{ type: "note", placeId: i.placeId, text: i.text ?? "" }];
    return i.url
      ? [{ type: "photo", url: i.url, placeId: i.placeId, caption: i.caption?.trim() ? i.caption : null, mediaFileId: i.mediaFileId ?? null }]
      : [];
  });
}

export const toPost = (dto: PostDto): Post => ({
  id: dto.id,
  author: toPostAuthor(dto.author),
  photos: dto.photos.map((p) => ({ url: p.url, placeId: p.placeId })),
  items: toPostItems(dto),
  splitContent: dto.splitContent ?? false,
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
  author: dto.author && toPostAuthor(dto.author),
  content: dto.content,
  deleted: dto.deleted,
  hidden: dto.hidden ?? false,
  replyCount: dto.replyCount ?? 0,
  createdAt: dto.createdAt,
});

export const toFeedPlace = (dto: FeedPlaceDto): FeedPlace => ({
  place: toPlace(dto.place),
  postIds: dto.postIds,
  postCount: dto.postCount,
});
