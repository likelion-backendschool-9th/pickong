import { toPlace } from "@/entities/place";
import { toUser } from "@/entities/user";
import type { FeedPlace, Post, PostAuthor, PostComment } from "../model";
import type { CommentDto, FeedPlaceDto, PostAuthorDto, PostDto } from "./dto";

export const toPostAuthor = (dto: PostAuthorDto): PostAuthor => ({
  id: dto.id,
  username: dto.username,
  nickname: dto.nickname,
  profileImageUrl: dto.profileImageUrl,
  region: dto.region ?? "",
});

export const toPost = (dto: PostDto): Post => ({
  id: dto.id,
  author: toPostAuthor(dto.author),
  photos: dto.photos.map((p) => ({ url: p.url, placeId: p.placeId })),
  places: dto.places.map(toPlace),
  content: dto.content,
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
  author: toUser(dto.author),
  content: dto.content,
  deleted: dto.deleted,
  createdAt: dto.createdAt,
});

export const toFeedPlace = (dto: FeedPlaceDto): FeedPlace => ({
  place: toPlace(dto.place),
  postIds: dto.postIds,
  postCount: dto.postCount,
});
