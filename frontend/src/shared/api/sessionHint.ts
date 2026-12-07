/**
 * 로그인 상태 표시 쿠키(#332). 백엔드가 토큰 쿠키를 쓸 때 함께 쓰고, 지울 때 함께 지웁니다.
 * 값은 Access Token 만료 시각(epoch 초)이고, 수명은 Refresh Token과 같습니다.
 * 토큰 쿠키는 HttpOnly라 스크립트가 읽을 수 없으므로, 이 쿠키로 "로그인했지만 Access가 곧 끝남"을 알아냅니다.
 */
export const SESSION_HINT_COOKIE = "pickong_session";

/** Access 만료 몇 초 전부터 미리 재발급할지. 요청이 가는 동안 만료되는 것을 막습니다. */
export const REFRESH_MARGIN_SECONDS = 30;

/**
 * 같은 탭에서 미리 재발급을 다시 시도하기까지 기다리는 시간.
 * 기기 시계가 서버보다 많이 빠르면 새로 받은 만료 시각도 이미 지난 것으로 보이므로, 요청마다 재발급하지 않게 막습니다.
 */
export const PRE_REFRESH_INTERVAL_MS = 60_000;

/**
 * 요청 전에 Access Token을 미리 재발급해야 하는지.
 * - 표시 쿠키가 없거나 숫자가 아니면 false: 비로그인이거나 이 쿠키가 생기기 전의 세션이므로 기존대로 401에 맡깁니다.
 * - 만료 시각 30초 전부터 true. 다만 마지막 시도 뒤 60초 안이면 false.
 */
export function shouldRefreshBeforeRequest(hint: string | null, nowMs: number, lastAttemptMs: number | null = null): boolean {
  if (hint === null || !/^\d+$/.test(hint)) return false;
  if (lastAttemptMs !== null && nowMs - lastAttemptMs < PRE_REFRESH_INTERVAL_MS) return false;
  return nowMs >= (Number(hint) - REFRESH_MARGIN_SECONDS) * 1000;
}
