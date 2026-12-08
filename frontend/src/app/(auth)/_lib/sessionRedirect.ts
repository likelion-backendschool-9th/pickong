import { hasSessionHint } from "@/shared/api/sessionHint";

/**
 * 시작 · 로그인 화면에서 피드로 보낼지 (#552).
 * - 로그인 상태 표시 쿠키가 있으면 보냅니다. Access가 끝났으면 피드에서 재발급하고, 실패하면 백엔드가 표시 쿠키를 지운 뒤 로그인으로 보냅니다.
 * - 로그인 실패 안내(?error=)가 붙어 왔으면 그 안내를 보여 줘야 해서 보내지 않습니다.
 *   재발급 실패로 온 로그인 화면(?error=SESSION_EXPIRED)이 다시 피드로 보내 반복 이동하지 않게 하는 조건이기도 합니다.
 */
export function shouldRedirectToFeed(hint: string | undefined, error: string | string[] | undefined): boolean {
  return error === undefined && hasSessionHint(hint);
}
