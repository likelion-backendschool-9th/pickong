import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { HttpError, RawResponse, type Ctx } from "../router.ts";
import { authRoutes } from "./auth.ts";

const base: Ctx = { params: {}, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} };
const route = (method: string, path: string) => authRoutes.find((r) => r.method === method && r.path === path)!;

/** 응답의 Set-Cookie 중 이름이 같은 쿠키 값 */
function cookieOf(response: RawResponse, name: string): string {
  const header = response.headers["Set-Cookie"];
  const found = (Array.isArray(header) ? header : [header]).find((c) => c.startsWith(name + "="));
  if (!found) throw new Error(name + " 쿠키가 응답에 없습니다");
  return found.split(";")[0].slice(name.length + 1);
}

/** 기존 회원(카카오)으로 소셜 로그인해 Refresh Token을 받습니다. */
function login(): string {
  const start = route("GET", "/api/v1/auth/oauth2/authorization/:provider").handler({ ...base, params: { provider: "kakao" } }) as RawResponse;
  const state = cookieOf(start, "pickong_oauth_state");
  const callback = route("GET", "/api/v1/auth/oauth2/callback/:provider").handler({
    ...base,
    params: { provider: "kakao" },
    query: new URLSearchParams({ state, code: "id:kakao-seoyeon" }),
    cookies: { pickong_oauth_state: state },
  }) as RawResponse;
  return cookieOf(callback, "pickong_rt");
}

function refresh(refreshToken: string): RawResponse {
  return route("POST", "/api/v1/auth/refresh").handler({ ...base, cookies: { pickong_rt: refreshToken } }) as RawResponse;
}

function refreshError(refreshToken: string): HttpError {
  try {
    refresh(refreshToken);
  } catch (e) {
    if (e instanceof HttpError) return e;
    throw e;
  }
  throw new Error("재발급이 실패해야 합니다");
}

beforeEach(() => vi.useFakeTimers({ now: new Date("2026-12-07T09:00:00Z"), toFake: ["Date"] }));
afterEach(() => vi.useRealTimers());

it("바뀐 지 30초 안에 옛 토큰으로 다시 오면 재시도로 보고 다시 발급하며, 응답을 못 받은 토큰은 폐기한다", () => {
  const first = login();
  const lost = cookieOf(refresh(first), "pickong_rt");

  vi.advanceTimersByTime(29_000);
  const retried = refresh(first);

  expect(retried.status).toBe(204);
  const next = cookieOf(retried, "pickong_rt");
  expect(next).not.toBe(lost);
  expect(refresh(next).status).toBe(204);
  // 받지 못한 토큰은 폐기됐고, 그 뒤 세션이 다시 이어졌으므로 이제는 재사용으로 감지됩니다.
  vi.advanceTimersByTime(31_000);
  expect(refreshError(lost).code).toBe("REFRESH_TOKEN_REUSED");
});

it("바뀐 지 30초가 지난 옛 토큰이 오면 REFRESH_TOKEN_REUSED, 같은 세션 전체가 폐기된다", () => {
  const first = login();
  const rotated = cookieOf(refresh(first), "pickong_rt");

  vi.advanceTimersByTime(30_000);

  expect(refreshError(first).code).toBe("REFRESH_TOKEN_REUSED");
  expect(refreshError(rotated).status).toBe(401);
});

it("로그아웃한 뒤에는 30초 안이어도 옛 토큰으로 재발급할 수 없다", () => {
  const first = login();
  const rotated = cookieOf(refresh(first), "pickong_rt");
  route("POST", "/api/v1/auth/logout").handler({ ...base, cookies: { pickong_rt: rotated } });

  expect(refreshError(first).status).toBe(401);
});
