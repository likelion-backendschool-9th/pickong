import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { authRoutes } from "./auth.ts";

/** 로그인 상태 표시 쿠키(pickong_session, #332)를 백엔드와 같이 토큰과 함께 쓰고 지우는지 확인합니다. */
describe("로그인 상태 표시 쿠키 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter(authRoutes);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const find = (setCookies: string[], name: string) => setCookies.find((c) => c.startsWith(name + "="))!;
  const pair = (setCookie: string) => setCookie.split(";")[0];

  /** 기존 회원(서연)으로 카카오 로그인하고 받은 Set-Cookie 목록 */
  async function signIn() {
    const start = await fetch(base + "/api/v1/auth/oauth2/authorization/kakao");
    const stateCookie = pair(find(start.headers.getSetCookie(), "pickong_oauth_state"));
    const callback = new URL("/api/v1/auth/oauth2/callback/kakao", base);
    callback.searchParams.set("state", decodeURIComponent(stateCookie.split("=")[1]));
    callback.searchParams.set("code", "id:kakao-seoyeon");
    const result = await fetch(callback, { headers: { cookie: stateCookie }, redirect: "manual" });
    return result.headers.getSetCookie();
  }

  const post = (path: string, cookie: string) => fetch(base + path, { method: "POST", headers: { cookie } });

  it("로그인 · 재발급하면 Access 만료 시각(epoch 초)을 HttpOnly 없이 Path=/로 쓴다", async () => {
    const before = Math.floor(Date.now() / 1000);
    const login = await signIn();
    const hint = find(login, "pickong_session");
    expect(hint).toContain("Path=/;");
    expect(hint).not.toContain("HttpOnly");
    expect(Number(pair(hint).split("=")[1])).toBeGreaterThan(before);

    const refreshed = await post("/api/v1/auth/refresh", pair(find(login, "pickong_rt")));
    expect(refreshed.status).toBe(204);
    expect(find(refreshed.headers.getSetCookie(), "pickong_session")).toMatch(/^pickong_session=\d+; Path=\/;/);
  });

  it("재발급에 실패하거나 로그아웃하면 표시 쿠키도 지운다", async () => {
    const failed = await post("/api/v1/auth/refresh", "pickong_rt=unknown");
    expect(failed.status).toBe(401);
    expect(find(failed.headers.getSetCookie(), "pickong_session")).toContain("Max-Age=0");

    const login = await signIn();
    const logout = await post("/api/v1/auth/logout", pair(find(login, "pickong_rt")));
    expect(find(logout.headers.getSetCookie(), "pickong_session")).toContain("Max-Age=0");
  });
});
