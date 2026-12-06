import type { AppNotification } from "@/entities/notification";
import { routes } from "@/shared/config/routes";

/** 알림 한 줄에 보여 줄 내용. 문구는 아이디 뒤에 붙는 부분입니다 ("jimin" + "님이 …") */
export interface NotificationView {
  action: string;
  /** 댓글 본문 첫 줄. 없으면 null */
  detail: string | null;
  href: string;
}

const quote = (text: string | null) => (text?.trim() ? `“${text.trim()}”` : null);

/** 알림 종류별 문구 · 이동 경로 (common_blueprint 5.16). 서버는 문구를 저장하지 않습니다. */
export function describeNotification(n: AppNotification): NotificationView {
  const post = n.postId ? routes.post(n.postId) : routes.user(n.actor.username);
  // 댓글 알림은 게시물을 열고 댓글 시트에서 그 댓글(답글이면 원래 댓글과 함께)을 맨 위에 보여 줌
  const comment = n.postId && n.commentId ? routes.postComment(n.postId, n.commentId) : post;
  switch (n.type) {
    case "FOLLOW":
      return { action: "님이 회원님을 팔로우했어요.", detail: null, href: routes.user(n.actor.username) };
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
