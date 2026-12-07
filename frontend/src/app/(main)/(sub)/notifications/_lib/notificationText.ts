import type { AppNotification } from "@/entities/notification";
import { routes } from "@/shared/config/routes";

/**
 * 알림 한 줄에 보여 줄 내용. 한 사람이 있는 알림은 문구가 아이디 뒤에 붙는 부분이고("jimin" + "님이 …"),
 * 한 사람이 없는 알림(일정 알림)은 문구가 한 문장입니다.
 */
export interface NotificationView {
  action: string;
  /** 댓글 본문 첫 줄. 없으면 null */
  detail: string | null;
  href: string;
}

const quote = (text: string | null) => (text?.trim() ? `“${text.trim()}”` : null);

const KST_OFFSET_MS = 9 * 60 * 60 * 1000;

/** ISO 시각의 한국 날짜 (YYYY-MM-DD). 보는 기기의 시간대와 상관없이 서버 푸시 문구와 같은 날로 셉니다 */
const kstYmd = (iso: string) => new Date(Date.parse(iso) + KST_OFFSET_MS).toISOString().slice(0, 10);

const addDays = (ymd: string, days: number) => {
  const d = new Date(`${ymd}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
};

/**
 * 알림을 만든 날(한국 시간) 기준으로 방문할 날을 부르는 말: 같은 날 "오늘", 다음 날 "내일", 그 밖은 "12월 8일".
 * 백엔드 푸시 문구(PushTexts.dayWord)와 같은 규칙입니다.
 */
export function planDayWord(planDate: string, createdAt: string): string {
  const created = kstYmd(createdAt);
  if (planDate === created) return "오늘";
  if (planDate === addDays(created, 1)) return "내일";
  const [, month, day] = planDate.split("-").map(Number);
  return `${month}월 ${day}일`;
}

/** 알림 종류별 문구 · 이동 경로 (common_blueprint 5.16). 서버는 문구를 저장하지 않습니다. */
export function describeNotification(n: AppNotification): NotificationView {
  if (n.type === "PLAN_REMINDER") {
    const plan = n.plan;
    if (!plan) return { action: "다가오는 일정이 있어요.", detail: null, href: routes.plans() };
    return {
      action: `${planDayWord(plan.date, n.createdAt)} “${plan.title}” 일정이 있어요.`,
      detail: null,
      href: routes.plan(plan.id),
    };
  }
  const who = n.actor?.username ?? "";
  const profile = routes.user(who);
  const post = n.postId ? routes.post(n.postId) : profile;
  // 댓글 알림은 게시물을 열고 댓글 시트에서 그 댓글(답글이면 원래 댓글과 함께)을 맨 위에 보여 줌
  const comment = n.postId && n.commentId ? routes.postComment(n.postId, n.commentId) : post;
  switch (n.type) {
    case "FOLLOW":
      return { action: "님이 회원님을 팔로우했어요.", detail: null, href: profile };
    case "FEED_LIKE":
      return { action: "님이 회원님의 게시물을 좋아해요.", detail: null, href: post };
    case "COMMENT":
      return { action: "님이 회원님의 게시물에 댓글을 남겼어요.", detail: quote(n.commentText), href: comment };
    case "COMMENT_REPLY":
      return { action: "님이 회원님의 댓글에 답글을 남겼어요.", detail: quote(n.commentText), href: comment };
    case "COMMENT_LIKE":
      return { action: "님이 회원님의 댓글을 좋아해요.", detail: quote(n.commentText), href: comment };
  }
}
