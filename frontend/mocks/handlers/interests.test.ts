import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { accountRoutes } from "./account.ts";
import { authRoutes } from "./auth.ts";
import { postRoutes } from "./posts.ts";

/** 관심사 mock(#595)이 백엔드 GET /interests, GET · PUT /me/interests와 같은 계약인지 확인함 */
describe("관심사 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter([...authRoutes, ...accountRoutes, ...postRoutes]);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const call = async (method: string, path: string, body?: unknown) => {
    const response = await fetch(`${base}${path}`, {
      method,
      headers: body === undefined ? {} : { "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : undefined };
  };

  it("목록: 묶음 4개, 장소 취향은 1~3개이고 카테고리 짝이 있다", async () => {
    const { json } = await call("GET", "/api/v1/interests");
    expect(json.groups.map((g: { group: string }) => g.group)).toEqual(["PLACE", "MOOD", "COMPANION", "COURSE_STYLE"]);
    expect(json.groups[0]).toMatchObject({ min: 1, max: 3 });
    expect(json.groups[0].items[0]).toEqual({ code: "CAFE_TOUR", label: "카페 투어", category: "CAFE" });
    expect(json.groups.flatMap((g: { items: unknown[] }) => g.items)).toHaveLength(27);
  });

  it("내 관심사: 처음엔 [], 목록 순서로 저장하고, 틀리면 400이고 기존 값은 그대로", async () => {
    expect((await call("GET", "/api/v1/me/interests")).json).toEqual({ interests: [] });
    expect((await call("PUT", "/api/v1/me/interests", { interests: ["SOLO", "CAFE_TOUR"] })).json).toEqual({
      interests: ["CAFE_TOUR", "SOLO"],
    });

    const cases: [unknown, string][] = [
      [{ interests: ["SOLO"] }, "INTEREST_COUNT_OUT_OF_RANGE"],
      [{}, "INTEREST_COUNT_OUT_OF_RANGE"],
      [{ interests: ["CAFE_TOUR", "SHOP", "DRINKS", "ATTRACTION"] }, "INTEREST_COUNT_OUT_OF_RANGE"],
      [{ interests: ["CAFE_TOUR", "CAFE_TOUR"] }, "INVALID_INTEREST"],
      [{ interests: ["CAFE_TOUR", "cafe_tour"] }, "INVALID_INTEREST"],
      [{ interests: ["CAFE_TOUR", 1] }, "INVALID_INTEREST"],
    ];
    for (const [body, code] of cases) {
      const res = await call("PUT", "/api/v1/me/interests", body);
      expect(res.status).toBe(400);
      expect(res.json.code).toBe(code);
    }
    expect((await call("GET", "/api/v1/me/interests")).json).toEqual({ interests: ["CAFE_TOUR", "SOLO"] });
  });
  it("추천 탭: 취향을 고르면 맞는 글(취향)과 나머지(탐색)를 섞고, 고르지 않으면 최신순 그대로다 (#602)", async () => {
    await call("PUT", "/api/v1/me/interests", { interests: ["CAFE_TOUR"] });
    const mixed = await call("GET", "/api/v1/feeds?tab=recommended&limit=50");
    expect(mixed.status).toBe(200);
    const ids: string[] = mixed.json.feeds.map((f: { id: string }) => f.id);
    expect(new Set(ids).size).toBe(ids.length);

    // 취향이 없으면 시각 내림차순과 같은 순서이고, 섞은 결과와 같은 글을 같은 개수로 돌려준다
    await call("PUT", "/api/v1/me/interests", { interests: ["SHOP"] });
    const other = await call("GET", "/api/v1/feeds?tab=recommended&limit=50");
    expect(other.json.feeds.map((f: { id: string }) => f.id).sort()).toEqual([...ids].sort());
  });
});
