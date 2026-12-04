import type { Visibility } from "@/shared/config/visibility";
import type { PlaceDto } from "@/entities/place";

/** 게시물 작성자 요약. 백엔드 FeedResponse.Author (화면은 아이디 · 프로필 사진 · 지역만 씀) */
export interface PostAuthorDto<Id extends string | null = string> {
  /** users.public_id */
  id: Id;
  username: string;
  /** 이름 ?? 아이디 (서버가 계산) */
  nickname: string;
  profileImageUrl: string | null;
  region: string | null;
}

export interface PostDto {
  /** 게시물 id. 백엔드 경로가 숫자 id를 받는 동안 숫자 id의 문자열 (#200) */
  id: string;
  author: PostAuthorDto;
  photos: { url: string; placeId: string | null }[];
  places: PlaceDto[];
  /** 게시물 본문. 본문 나누기를 켜고 비워 두면 null (#308) */
  content: string | null;
  /** 사진 · 텍스트를 보여 줄 순서대로 (#308). 예전 응답 · mock에는 없을 수 있음 */
  items?: {
    type: "PHOTO" | "NOTE";
    url: string | null;
    placeId: string | null;
    caption: string | null;
    text: string | null;
    /** 작성자 본인이 볼 때만 값 (#327) */
    mediaFileId?: number | null;
  }[];
  /** 사진마다 한마디 쓰기 (#308). 예전 응답 · mock에는 없을 수 있음 */
  splitContent?: boolean;
  visibility: Visibility;
  likeCount: number;
  commentCount: number;
  isLiked: boolean;
  isBookmarked: boolean;
  createdAt: string;
}

/** 댓글. 백엔드 CommentResponse(#207). 작성자는 게시물과 같은 요약 */
export interface CommentDto {
  id: string;
  postId: string;
  parentId: string | null;
  /** 숨긴 댓글을 남이 볼 때는 null (#233). 탈퇴한 사용자는 author.id만 null (#103) */
  author: PostAuthorDto<string | null> | null;
  content: string | null;
  // 소프트 삭제된 댓글 여부 — true면 대댓글이 남아있어 목록에 보이는 상태
  deleted: boolean;
  hidden?: boolean;
  /** 살아 있는 답글 수 (최상위 댓글만 의미 있음). 0보다 크면 답글 페이지를 불러옴 */
  replyCount?: number;
  createdAt: string;
}

/** 댓글 하나 (#319). 찾는 댓글이 답글이면 comment는 원래 댓글, reply는 그 답글 */
export interface CommentThreadDto {
  comment: CommentDto;
  reply: CommentDto | null;
}

/** 댓글 · 답글 커서 페이지. 백엔드 CommentPageResponse: comments, nextCursor(Long), hasNext */
export interface CommentPageDto {
  comments: CommentDto[];
  nextCursor: number | null;
  hasNext: boolean;
}

export interface FeedPlaceDto {
  place: PlaceDto;
  postIds: string[];
  postCount: number;
}

/**
 * 피드 목록 커서 페이지. 백엔드 FeedPageResponse 계약: feeds, nextCursor, hasNext
 * nextCursor는 알아보기 어려운 문자열(작성 시각 + 게시물 공개 id, #200). 다음 요청의 cursor로 그대로 보냄
 */
export interface FeedPageDto {
  feeds: PostDto[];
  nextCursor: string | null;
  hasNext: boolean;
}
