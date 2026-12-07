import type { NotificationRow } from "./types.ts";

const ago = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();

/** 내 계정(u-seoyeon)이 받은 알림. 최근 것이 큰 id. 댓글 알림은 fixtures/posts.ts의 댓글, 일정 알림은 fixtures/plans.ts의 일정을 가리킴 */
export const notifications: NotificationRow[] = [
  { id: "8", type: "FOLLOW", actorId: "u-jimin", postId: null, commentId: null, createdAt: ago(12), read: false },
  { id: "7", type: "COMMENT", actorId: "u-minsu", postId: "post-5", commentId: "cm-6", createdAt: ago(45), read: false },
  { id: "6", type: "FEED_LIKE", actorId: "u-haeun", postId: "post-5", commentId: null, createdAt: ago(60 * 2), read: false },
  { id: "5", type: "COMMENT_REPLY", actorId: "u-jimin", postId: "post-5", commentId: "cm-5", createdAt: ago(60 * 5), read: true },
  { id: "4", type: "COMMENT_LIKE", actorId: "u-yujin", postId: "post-1", commentId: "cm-7", createdAt: ago(60 * 9), read: true },
  { id: "3", type: "FEED_LIKE", actorId: "u-minsu", postId: "post-6", commentId: null, createdAt: ago(60 * 26), read: true },
  { id: "2", type: "FOLLOW", actorId: "u-yujin", postId: null, commentId: null, createdAt: ago(60 * 24 * 3), read: true },
  { id: "1", type: "FOLLOW", actorId: "u-haeun", postId: null, commentId: null, createdAt: ago(60 * 24 * 6), read: true },
  // 일정 알림: plan-1(2026-11-21) 전날 20시(한국 시간)에 만든 것 → "내일 …"
  { id: "0", type: "PLAN_REMINDER", actorId: null, postId: null, planId: "plan-1", commentId: null, createdAt: "2026-11-20T11:00:00Z", read: true },
];
