import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { authRoutes } from "./auth.ts";

/** 모든 기기에서 로그아웃(#554) mock이 백엔드처럼 이 회원의 세션을 모두 폐기하는지 확인합니다. */
describe("모든 기기에서 로그아웃 mock", () => {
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

  /** 기존 회원(서연)으로 카카오 로그인하고 받은 Access · Refresh 쿠키 */
  async function signIn() {
    const start = await fetch(base + "/api/v1/auth/oauth2/authorization/kakao");
    const stateCookie = pair(find(start.headers.getSetCookie(), "pickong_oauth_state"));
    const callback = new URL("/api/v1/auth/oauth2/callback/kakao", base);
    callback.searchParams.set("state", decodeURIComponent(stateCookie.split("=")[1]));
    callback.searchParams.set("code", "id:kakao-seoyeon");
    const result = await fetch(callback, { headers: { cookie: stateCookie }, redirect: "manual" });
    const cookies = result.headers.getSetCookie();
    return { access: pair(find(cookies, "pickong_at")), refresh: pair(find(cookies, "pickong_rt")) };
  }

  const post = (path: string, cookie: string) => fetch(base + path, { method: "POST", headers: { cookie } });

  it("204와 함께 이 기기의 쿠키를 지우고, 다른 기기의 재발급도 401이 된다", async () => {
    const phone = await signIn();
    const laptop = await signIn();

    const result = await post("/api/v1/auth/logout-all", `${phone.access}; ${phone.refresh}`);

    expect(result.status).toBe(204);
    const cleared = result.headers.getSetCookie();
    for (const name of ["pickong_at", "pickong_rt", "pickong_session"]) expect(find(cleared, name)).toContain("Max-Age=0");
    expect((await post("/api/v1/auth/refresh", phone.refresh)).status).toBe(401);
    expect((await post("/api/v1/auth/refresh", laptop.refresh)).status).toBe(401);
  });

  it("로그인하지 않았으면 401이고 세션은 그대로다", async () => {
    const device = await signIn();

    expect((await post("/api/v1/auth/logout-all", device.refresh)).status).toBe(401);
    expect((await post("/api/v1/auth/refresh", device.refresh)).status).toBe(204);
  });
});
