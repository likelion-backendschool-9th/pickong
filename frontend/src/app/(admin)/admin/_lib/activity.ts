import { routes } from "@/shared/config/routes";
import type { ActivityEvent } from "../_api/operationsApi";

/**
 * 최근 활동을 누르면 갈 곳. 관리자 화면 안에서 엶: 회원 화면(/posts, /users)은 회원 로그인이 필요해
 * 관리자 계정으로는 소셜 로그인으로 가기 때문 (#578)
 * 신고는 신고 목록, 게시물 · 댓글은 관리자 게시물 상세, 가입은 관리자 회원 목록에서 그 아이디로 검색
 */
export function activityTarget(event: Pick<ActivityEvent, "type" | "username" | "feedId">): string {
  if (event.type === "REPORT") return routes.adminReports();
  if (event.feedId) return routes.adminContent(event.feedId);
  return `${routes.adminUsers()}?${new URLSearchParams({ q: event.username })}`;
}
