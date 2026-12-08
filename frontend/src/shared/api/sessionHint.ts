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
 * 다시 로그인하지 않고 들어갈 수 있는 상태인지 (#552). 시작 · 로그인 화면이 피드로 보낼지 정할 때 씁니다.
 * 표시 쿠키는 수명이 Refresh Token과 같고 재발급이 실패하면 백엔드가 지우므로, 값이 있으면 로그인 상태로 봅니다.
 * Access가 이미 끝났어도 true입니다: 피드에서 재발급하고, 실패하면 그 화면이 로그인으로 보냅니다.
 */
export function hasSessionHint(hint: string | null | undefined): boolean {
  return typeof hint === "string" && /^\d+$/.test(hint);
}

/**
 * 요청 전에 Access Token을 미리 재발급해야 하는지.
 * - 표시 쿠키가 없거나 숫자가 아니면 false: 비로그인이거나 이 쿠키가 생기기 전의 세션이므로 기존대로 401에 맡깁니다.
 * - 만료 시각 30초 전부터 true. 다만 마지막 시도 뒤 60초 안이면 false.
 */
export function shouldRefreshBeforeRequest(hint: string | null, nowMs: number, lastAttemptMs: number | null = null): boolean {
  if (!hasSessionHint(hint)) return false;
  if (lastAttemptMs !== null && nowMs - lastAttemptMs < PRE_REFRESH_INTERVAL_MS) return false;
  return nowMs >= (Number(hint) - REFRESH_MARGIN_SECONDS) * 1000;
}
