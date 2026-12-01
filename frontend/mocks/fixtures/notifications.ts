import type { NotificationRow } from "./types.ts";

const ago = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();

/** 내 계정(u-seoyeon)이 받은 알림. 최근 것이 큰 id */
export const notifications: NotificationRow[] = [
  { id: "8", type: "FOLLOW", actorId: "u-jimin", postId: null, commentId: null, commentText: null, createdAt: ago(12), read: false },
  {
    id: "7",
    type: "COMMENT",
    actorId: "u-minsu",
    postId: "post-5",
    commentId: "cm-n2",
    commentText: "이 길 진짜 좋아요! 주말에 가 봐야겠어요\n사진도 너무 예뻐요",
    createdAt: ago(45),
    read: false,
  },
  { id: "6", type: "FEED_LIKE", actorId: "u-haeun", postId: "post-5", commentId: null, commentText: null, createdAt: ago(60 * 2), read: false },
  {
    id: "5",
    type: "COMMENT_REPLY",
    actorId: "u-jimin",
    postId: "post-1",
    commentId: "cm-n1",
    commentText: "오전 11시쯤이요! 햇빛이 제일 좋아요.",
    createdAt: ago(60 * 5),
    read: true,
  },
  {
    id: "4",
    type: "COMMENT_LIKE",
    actorId: "u-yujin",
    postId: "post-1",
    commentId: "cm-n0",
    commentText: "창가 자리 사진 너무 좋아요.",
    createdAt: ago(60 * 9),
    read: true,
  },
  { id: "3", type: "FEED_LIKE", actorId: "u-minsu", postId: "post-6", commentId: null, commentText: null, createdAt: ago(60 * 26), read: true },
  { id: "2", type: "FOLLOW", actorId: "u-yujin", postId: null, commentId: null, commentText: null, createdAt: ago(60 * 24 * 3), read: true },
  { id: "1", type: "FOLLOW", actorId: "u-haeun", postId: null, commentId: null, commentText: null, createdAt: ago(60 * 24 * 6), read: true },
];
