import "server-only";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { hasSessionHint, SESSION_HINT_COOKIE } from "@/shared/api/sessionHint";
import { routes } from "@/shared/config/routes";

/**
 * 로그인한 채로 시작 · 로그인 화면에 오면 피드로 보냅니다 (#552).
 * 토큰 쿠키는 HttpOnly이고 Refresh 쿠키는 /api/v1/auth에만 실리므로, 경로가 /인 로그인 상태 표시 쿠키로 판단합니다.
 */
export async function redirectIfSignedIn(): Promise<void> {
  if (hasSessionHint((await cookies()).get(SESSION_HINT_COOKIE)?.value)) redirect(routes.feed());
}
