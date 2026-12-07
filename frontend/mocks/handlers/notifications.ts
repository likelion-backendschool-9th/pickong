import { canView, db, findUser } from "../db.ts";
import type { NotificationRow } from "../fixtures/types.ts";
import { HttpError, type Route } from "../router.ts";

/**
 * 앱 안 알림 (common_blueprint 5.16). mock에는 다른 사람이 없어 새 알림이 생기지 않고, 실시간 소식도 보내지 않습니다.
 * 보이는 알림은 한 사람이 있고(일정 알림은 없음), 게시물을 볼 수 있고, 댓글 알림이면 댓글이 지워지지 않았고, 일정 알림이면 일정이
 * 남아 있는 것만 흉내 냅니다(차단 · 정지 · 숨김은 흉내 내지 않음). 일정 알림을 정해진 시각에 만드는 일은 흉내 내지 않습니다.
 */

const firstLine = (text: string | null) => (text === null ? null : text.split("\n")[0].slice(0, 100));

const commentOf = (n: NotificationRow) =>
  n.commentId ? db.comments.find((c) => c.id === n.commentId && !c.deleted && !c.hidden) : undefined;

const planOf = (n: NotificationRow) => (n.planId ? db.plans.find((p) => p.id === n.planId) : undefined);

const visible = () =>
  db.notifications
    .filter((n) => (n.type === "PLAN_REMINDER" ? !!planOf(n) : !!n.actorId && !!findUser(n.actorId)))
    .filter((n) => !n.commentId || commentOf(n))
    .filter((n) => {
      if (!n.postId) return true;
      const post = db.posts.find((p) => p.id === n.postId);
      return !!post && canView(post.authorId, post.visibility);
    })
    .sort((a, b) => Number(b.id) - Number(a.id));

function notificationDto(n: NotificationRow) {
  const actor = n.actorId ? findUser(n.actorId) : undefined;
  const post = n.postId ? db.posts.find((p) => p.id === n.postId) : undefined;
  const plan = planOf(n);
  return {
    id: n.id,
    type: n.type,
    actor: actor
      ? { id: actor.id, username: actor.username, nickname: actor.nickname, profileImageUrl: actor.profileImageUrl }
      : null,
    postId: n.postId,
    commentId: n.commentId,
    commentText: firstLine(commentOf(n)?.content ?? null),
    postHasPhoto: (post?.photos.length ?? 0) > 0,
    plan: plan ? { id: plan.id, title: plan.title, date: plan.date } : null,
    read: n.read,
    createdAt: n.createdAt,
  };
}

export const notificationRoutes: Route[] = [
  {
    method: "GET",
    path: "/api/v1/notifications",
    delay: 200,
    handler: ({ query }) => {
      const cursor = query.get("cursor");
      const size = Number(query.get("size") ?? 20);
      if (!Number.isInteger(size) || size < 1 || size > 50) throw new HttpError(400, "INVALID_INPUT", "size는 1 이상 50 이하여야 합니다");
      const rows = visible().filter((n) => !cursor || Number(n.id) < Number(cursor));
      const items = rows.slice(0, size);
      return { items: items.map(notificationDto), nextCursor: rows.length > size ? items[items.length - 1].id : null };
    },
  },
  {
    method: "GET",
    path: "/api/v1/notifications/unread-count",
    handler: () => ({ count: visible().filter((n) => !n.read).length }),
  },
  {
    method: "PATCH",
    path: "/api/v1/notifications/:id/read",
    handler: ({ params }) => {
      const n = db.notifications.find((x) => x.id === params.id);
      if (!n) throw new HttpError(404, "NOTIFICATION_NOT_FOUND", "알림을 찾을 수 없어요.");
      n.read = true;
      return undefined;
    },
  },
  {
    method: "POST",
    path: "/api/v1/notifications/read-all",
    handler: () => {
      for (const n of db.notifications) n.read = true;
      return undefined;
    },
  },
];
