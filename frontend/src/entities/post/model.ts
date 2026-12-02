import type { Visibility } from "@/shared/config/visibility";
import type { Place } from "@/entities/place";

/** 게시물의 사진 한 장. 사진마다 장소를 하나씩 연결할 수 있습니다 (없을 수도 있음). */
export interface PostPhoto {
  url: string;
  placeId: string | null;
}

/** 게시물 작성자 요약 (화면에 아이디 · 프로필 사진 · 지역만 보여 줌) */
export interface PostAuthor {
  id: string;
  username: string;
  nickname: string;
  profileImageUrl: string | null;
  region: string;
}

export interface Post {
  id: string;
  author: PostAuthor;
  photos: PostPhoto[];
  /** 사진들에 연결된 장소 (중복 제거, 사진 순서) */
  places: Place[];
  content: string;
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
  author: PostAuthor;
  content: string | null;
  // 소프트 삭제 여부 — true면 대댓글이 남아있어 "삭제된 댓글입니다"로 표시
  deleted: boolean;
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

/** index번째 사진에 연결된 장소. 없으면 null */
export function placeOfPhoto(post: Post, index: number): Place | null {
  const placeId = post.photos[index]?.placeId;
  return placeId ? (post.places.find((p) => p.id === placeId) ?? null) : null;
}
