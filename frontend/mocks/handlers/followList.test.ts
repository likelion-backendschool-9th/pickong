import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { createRouter } from "../router.ts";
import { userRoutes } from "./users.ts";

/** 팔로워 · 팔로잉 목록 mock (#358)이 백엔드 GET /users/{username}/followers · following과 같은 규칙인지 확인합니다. */
describe("팔로워 · 팔로잉 목록 mock", () => {
  let server: Server;
  let base: string;
  const saved = { follows: [...db.follows], blocks: [...db.blocks] };

  beforeAll(async () => {
    const router = createRouter(userRoutes);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });

  afterEach(() => {
    db.follows = [...saved.follows];
    db.blocks = [...saved.blocks];
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const get = async (path: string) => {
    const response = await fetch(`${base}${path}`);
    return { status: response.status, json: await response.json() };
  };
  const others = () => db.users.filter((u) => u.id !== ME_ID);

  it("최근 팔로우순, 나와 차단 사이인 회원은 뺀다", async () => {
    const [target, a, b, c] = others();
    db.follows = [
      [a.id, target.id],
      [b.id, target.id],
      [c.id, target.id],
    ];
    db.blocks = [[ME_ID, c.id]];

    const res = await get(`/api/v1/users/${target.username}/followers`);
    expect(res.status).toBe(200);
    expect(res.json.map((u: { username: string }) => u.username)).toEqual([b.username, a.username]);
  });

  it("상대만 나를 차단했으면 404 USER_NOT_FOUND, 내가 차단했으면 빈 목록", async () => {
    const [target, a] = others();
    db.follows = [[target.id, a.id]];

    db.blocks = [[target.id, ME_ID]];
    const hidden = await get(`/api/v1/users/${target.username}/following`);
    expect([hidden.status, hidden.json.code]).toEqual([404, "USER_NOT_FOUND"]);

    db.blocks = [[target.id, ME_ID], [ME_ID, target.id]];
    expect((await get(`/api/v1/users/${target.username}/following`)).json).toEqual([]);
  });
});
