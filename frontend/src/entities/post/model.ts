import type { Visibility } from "@/shared/config/visibility";
import type { Place } from "@/entities/place";

/** 게시물의 사진 한 장. 사진마다 장소를 하나씩 연결할 수 있습니다 (없을 수도 있음). */
export interface PostPhoto {
  url: string;
  placeId: string | null;
}

/**
 * 게시물 항목 하나 (#308 · #324). 피드에서 넘겨 보는 장면 하나
 * - 사진: 사진 + 장소 + 한마디(사진 아래에 보이는 사진마다의 글)
 * - 텍스트: 사진 자리에 보이는 글 카드 + 장소
 */
export type PostItem =
  | {
      type: "photo";
      url: string;
      placeId: string | null;
      caption: string | null;
      /** 사진 기록 id. 작성자 본인이 볼 때만 값(수정할 때 남길 사진을 다시 보냄, #327), 아니면 null */
      mediaFileId: number | null;
    }
  | { type: "note"; placeId: string | null; text: string };

/** 게시물 작성자 요약 (화면에 아이디 · 프로필 사진 · 지역만 보여 줌) */
export interface PostAuthor<Id extends string | null = string> {
  id: Id;
  username: string;
  nickname: string;
  profileImageUrl: string | null;
  region: string;
}

export interface Post {
  id: string;
  author: PostAuthor;
  photos: PostPhoto[];
  /** 사진 · 텍스트를 보여 줄 순서대로 (#324). 피드 카드는 이것으로 넘겨 봄 */
  items: PostItem[];
  /** 사진들에 연결된 장소 (중복 제거, 사진 순서) */
  places: Place[];
  content: string;
  /** 사진마다 한마디 쓰기 (splitContent, #308). 수정 화면이 그대로 이어받음 */
  splitContent: boolean;
  /** 목록 한 줄 미리보기에 쓰는 글: 본문, 본문이 없으면(본문 나누기, #308) 항목 순서상 첫 한마디 · 텍스트 글 */
  previewText: string;
  visibility: Visibility;
  likeCount: number;
  commentCount: number;
  isLiked: boolean;
  isBookmarked: boolean;
  createdAt: string;
}

export interface PostComment {
  id: string;
  postId: string;
  parentId: string | null;
  /** 숨긴 댓글을 남이 볼 때는 null (#233). 탈퇴한 사용자는 author.id만 null (#103) */
  author: PostAuthor<string | null> | null;
  content: string | null;
  // 소프트 삭제 여부 — true면 대댓글이 남아있어 "삭제된 댓글입니다"로 표시
  deleted: boolean;
  /** 관리자가 숨긴 댓글. 작성자 본인이면 content가 있고, 남이면 content · author가 null */
  hidden: boolean;
  /** 살아 있는 답글 수 (최상위 댓글만 의미 있음). "답글 N개 보기"에 씀 */
  replyCount: number;
  createdAt: string;
}

/** 댓글 하나와 그 자리 (#319, 알림에서 댓글로 바로 갈 때). 답글이면 comment는 원래 댓글 */
export interface CommentThread {
  comment: PostComment;
  reply: PostComment | null;
}

export interface FeedPlace {
  place: Place;
  postIds: string[];
  postCount: number;
}

/** index번째 항목(사진 · 텍스트)에 연결된 장소. 없거나 보는 사람이 볼 수 없으면 null (#324) */
export function placeOfItem(post: Post, index: number): Place | null {
  const placeId = post.items[index]?.placeId;
  return placeId ? (post.places.find((p) => p.id === placeId) ?? null) : null;
}

/** 그리드 썸네일 · 공유 카드에 쓸 첫 사진 주소. 사진 없이 텍스트만 있으면 null */
export function firstPhotoUrl(post: Post): string | null {
  const photo = post.items.find((i) => i.type === "photo");
  return photo?.type === "photo" ? photo.url : null;
}

/** 넘겨 볼 장면 수 (사진 + 텍스트). 그리드의 '여러 장' 표시에 씀 */
export function countItems(post: Post): number {
  return post.items.length;
}

/** 사진이 없을 때 그리드 썸네일에 보일 첫 텍스트. 없으면 null */
export function firstNoteText(post: Post): string | null {
  const note = post.items.find((i) => i.type === "note");
  return note?.type === "note" ? note.text : null;
}

/**
 * 사진 · 텍스트 수 요약 (#324 리뷰): "사진 2 · 텍스트 1", 없는 쪽은 빼고, 둘 다 없으면 "글만"
 * 게시 완료 화면 · 검색 결과가 씀 (사진 수만 세면 텍스트만 올린 게시물이 '사진 0장'으로 보였음)
 */
export function itemCountLabel(post: Post): string {
  const photos = post.items.filter((i) => i.type === "photo").length;
  const notes = post.items.length - photos;
  const parts = [photos ? `사진 ${photos}` : "", notes ? `텍스트 ${notes}` : ""].filter(Boolean);
  return parts.length ? parts.join(" · ") : "글만";
}
