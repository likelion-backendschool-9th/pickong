import { ApiError, SESSION_EXPIRED } from "./errors";
import { SESSION_HINT_COOKIE, shouldRefreshBeforeRequest } from "./sessionHint";

type Method = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

interface RequestOptions {
  query?: Record<string, string | number | undefined | null>;
  body?: unknown;
  signal?: AbortSignal;
  expectedStatus?: number;
}

/**
 * 브라우저가 요청하는 API 경로 앞부분. next.config.ts의 rewrites가 백엔드 또는 mock으로 전달합니다.
 * API 요청뿐 아니라 소셜 로그인 시작 주소처럼 페이지 이동으로 여는 API 주소도 이 값으로 만듭니다.
 */
export const API_BASE = "/api/v1";

/** 인증 경로(재발급 · 로그아웃 · 온보딩 등)는 401이 와도 재발급을 시도하지 않고 그대로 오류를 돌려줍니다. */
const AUTH_PATH_PREFIX = "/auth/";
/** 인증 경로 중 로그인이 필요한 것. 회원 경로처럼 Access Token을 재발급하며 보냅니다. */
const MEMBER_AUTH_PATHS = ["/auth/logout-all"];

/**
 * CSRF 이중 제출: 서버가 내려준 XSRF-TOKEN 쿠키 값을 쓰기 요청의 X-XSRF-TOKEN 헤더로 보냅니다.
 * 다른 사이트는 이 쿠키를 읽을 수 없어 헤더를 만들 수 없습니다. 이름은 Spring Security 기본값입니다.
 */
const CSRF_COOKIE = "XSRF-TOKEN";
const CSRF_HEADER = "X-XSRF-TOKEN";
/** CSRF 헤더가 없거나 맞지 않을 때 서버가 보내는 403 code */
const INVALID_CSRF_TOKEN = "INVALID_CSRF_TOKEN";

/** 여러 탭이 같은 Refresh Token으로 동시에 재발급하지 않도록 거는 브라우저 잠금(Web Locks) 이름 */
export const REFRESH_LOCK = "pickong-token-refresh";

/** 브라우저 쿠키 하나를 읽습니다. 서버 렌더링 중이거나 쿠키가 없으면 null */
export function readCookie(name: string): string | null {
  if (typeof document === "undefined") return null;
  for (const part of document.cookie.split(";")) {
    const [key, ...rest] = part.trim().split("=");
    if (key === name) return decodeURIComponent(rest.join("="));
  }
  return null;
}

/**
 * fetch를 한 번 보냅니다. 쓰기 요청이면 CSRF 헤더를 붙이고, 403 INVALID_CSRF_TOKEN이면 쿠키를 다시 읽어 한 번만 재시도합니다.
 * 처음 쓰기 요청 전에 쿠키가 아직 없거나 바뀐 경우, 서버가 그 403 응답에 새 XSRF-TOKEN 쿠키를 담아 주기 때문에 재시도는 통과합니다.
 */
async function send(method: Method, url: string, init: { body?: string; signal?: AbortSignal } = {}): Promise<Response> {
  const attempt = () => {
    const headers: Record<string, string> = {};
    if (init.body !== undefined) headers["Content-Type"] = "application/json";
    const csrf = method === "GET" ? null : readCookie(CSRF_COOKIE);
    if (csrf) headers[CSRF_HEADER] = csrf;
    return fetch(url, { method, headers, body: init.body, signal: init.signal, credentials: "include" });
  };

  const response = await attempt();
  if (response.status !== 403 || method === "GET") return response;
  const data = await response.clone().json().catch(() => null);
  return data?.code === INVALID_CSRF_TOKEN ? attempt() : response;
}

/**
 * 같은 브라우저의 다른 탭과 재발급이 겹치지 않도록 잠금 안에서 실행합니다.
 * Refresh Token은 쓸 때마다 바뀝니다(로테이션). 두 탭이 같은 토큰으로 동시에 재발급하면 서버는 둘 다 받아 주지만
 * (30초 재시도 유예), 두 응답이 거꾸로 도착하면 브라우저에 먼저 폐기된 토큰이 남아 다음 재발급에서 세션이 끝날 수 있습니다.
 * 줄을 서면 잠금은 응답(Set-Cookie)을 받은 뒤 풀리므로, 뒤 탭은 앞 탭이 받아 둔 새 Refresh Token 쿠키로 요청해 문제가 없습니다.
 * Web Locks를 지원하지 않는 환경(테스트 · 아주 오래된 브라우저)에서는 잠금 없이 실행합니다.
 */
async function withRefreshLock<T>(task: () => Promise<T>): Promise<T> {
  const locks = typeof navigator !== "undefined" ? navigator.locks : undefined;
  // locks.request는 task가 돌려준 Promise를 한 번 더 감싸서 돌려주므로 await로 풉니다.
  return locks ? await locks.request(REFRESH_LOCK, task) : task();
}

let refreshing: Promise<boolean> | null = null;

/**
 * Refresh Token(httpOnly 쿠키)으로 Access Token을 다시 받습니다.
 * - 한 탭 안: 동시에 여러 요청이 401을 받아도 재발급 요청은 하나만 보냅니다.
 * - 여러 탭 사이: Web Locks로 한 번에 한 탭만 재발급합니다.
 */
export function refreshSession(): Promise<boolean> {
  refreshing ??= withRefreshLock(() => send("POST", `${API_BASE}/auth/refresh`))
    .then((response) => response.ok)
    .catch(() => false)
    .finally(() => {
      refreshing = null;
    });
  return refreshing;
}

let lastPreRefreshAt: number | null = null;

/**
 * 로그인 상태 표시 쿠키(#332)로 Access Token이 끝났거나 곧 끝나는 것을 알면 요청 전에 미리 재발급합니다.
 * Access 쿠키는 만료되면 브라우저가 지워서, 공개 경로(게시물 · 프로필 등)는 401 대신 비로그인 결과(404 등)를 돌려줍니다.
 * 그러면 401 재발급이 일어나지 않아 로그인한 사용자에게 "없는 페이지"가 보이므로, 요청을 보내기 전에 바로잡습니다.
 * 재발급에 실패해도 요청은 그대로 보냅니다. 백엔드가 실패 응답에서 표시 쿠키까지 지우므로 비로그인으로 이어집니다.
 * 다른 요청이 이미 재발급 중이면(60초 제한에 걸려도) 그 결과를 기다린 뒤 보냅니다. 안 그러면 끝난 Access로 먼저 나갑니다.
 * 돌려주는 값: 재발급 결과(성공 true · 실패 false), 재발급하지 않았으면 null
 */
async function refreshIfExpiring(): Promise<boolean | null> {
  if (refreshing) return refreshing;
  const now = Date.now();
  if (!shouldRefreshBeforeRequest(readCookie(SESSION_HINT_COOKIE), now, lastPreRefreshAt)) return null;
  lastPreRefreshAt = now;
  return refreshSession();
}

/**
 * fetch 래퍼. 모든 API 호출은 이 함수를 거칩니다.
 * 브라우저에서는 같은 출처의 /api/v1/*로 요청하고, next.config.ts의 rewrites가 백엔드 또는 mock으로 전달합니다.
 * 회원 경로는 Access Token이 끝났으면 요청 전에 미리 재발급합니다(refreshIfExpiring).
 * 401을 받으면 Access Token을 한 번 재발급하고 다시 요청합니다. 재발급도 실패하면 SESSION_EXPIRED 오류를 던집니다.
 */
async function request<T>(method: Method, path: string, options: RequestOptions = {}, retried = false): Promise<T> {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(options.query ?? {})) {
    if (value !== undefined && value !== null && value !== "") search.set(key, String(value));
  }
  const url = `${API_BASE}${path}${search.size ? `?${search}` : ""}`;

  const memberPath = MEMBER_AUTH_PATHS.includes(path) || (!path.startsWith(AUTH_PATH_PREFIX) && !path.startsWith("/admin/"));
  const preRefreshed = memberPath && !retried ? await refreshIfExpiring() : null;

  let response: Response;
  try {
    response = await send(method, url, {
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
      signal: options.signal,
    });
  } catch (cause) {
    if ((cause as Error).name === "AbortError") throw cause;
    throw new ApiError(0, "NETWORK", "서버에 연결할 수 없어요. 백엔드나 mock 서버가 실행 중인지 확인해 주세요.");
  }

  // 관리자 계정은 회원과 별개입니다. 관리자 401로 회원 Refresh Token을 사용하거나 소셜 로그인으로 보내지 않습니다.
  if (response.status === 401 && memberPath) {
    // 방금 미리 재발급이 실패했으면 세션이 끝난 것이므로 같은 요청에서 다시 재발급하지 않습니다.
    if (!retried && preRefreshed !== false && (await refreshSession())) return request<T>(method, path, options, true);
    throw new ApiError(401, SESSION_EXPIRED, "로그인이 필요해요. 다시 로그인해 주세요.");
  }

  if (response.ok && options.expectedStatus !== undefined && response.status !== options.expectedStatus) {
    throw new ApiError(response.status, "UNEXPECTED_STATUS", "응답을 확인할 수 없어요. 잠시 후 다시 시도해 주세요.");
  }
  if (response.status === 204) return undefined as T;

  const data = await response.json().catch(() => null);
  if (!response.ok) {
    throw new ApiError(
      response.status,
      data?.code ?? "UNKNOWN",
      data?.message ?? "요청을 처리하지 못했어요.",
    );
  }
  return data as T;
}

export const http = {
  get: <T>(path: string, options?: RequestOptions) => request<T>("GET", path, options),
  post: <T>(path: string, body?: unknown, options?: Pick<RequestOptions, "expectedStatus">) =>
    request<T>("POST", path, { body, ...options }),
  put: <T>(path: string, body?: unknown) => request<T>("PUT", path, { body }),
  patch: <T>(path: string, body?: unknown) => request<T>("PATCH", path, { body }),
  delete: <T>(path: string, body?: unknown) => request<T>("DELETE", path, { body }),
};
