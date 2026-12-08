import "server-only";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { SESSION_HINT_COOKIE } from "@/shared/api/sessionHint";
import { routes } from "@/shared/config/routes";
import { shouldRedirectToFeed } from "./sessionRedirect";

/**
 * 로그인한 채로 시작 · 로그인 화면에 오면 피드로 보냅니다 (#552). 판단은 shouldRedirectToFeed.
 * 토큰 쿠키는 HttpOnly이고 Refresh 쿠키는 /api/v1/auth에만 실리므로, 경로가 /인 로그인 상태 표시 쿠키로 판단합니다.
 *
 * @param error 로그인 화면의 실패 안내(?error=). 있으면 보내지 않습니다
 */
export async function redirectIfSignedIn(error?: string | string[]): Promise<void> {
  if (shouldRedirectToFeed((await cookies()).get(SESSION_HINT_COOKIE)?.value, error)) redirect(routes.feed());
}
