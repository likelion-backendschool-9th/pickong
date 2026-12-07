import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { accountRoutes } from "./account.ts";

/** 기본 공개 범위 mock (#482)이 백엔드 GET · PUT /me/default-visibility와 같은 계약인지 확인합니다. */
describe("기본 공개 범위 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter([...accountRoutes]);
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

  it("기본은 게시물 = PUBLIC, 컬렉션 = PRIVATE이고, 두 값 모두 정확해야 바뀜", async () => {
    const path = "/api/v1/me/default-visibility";
    expect((await call("GET", path)).json).toEqual({ post: "PUBLIC", collection: "PRIVATE" });

    for (const bad of [{ post: "PUBLIC" }, { post: "public", collection: "PRIVATE" }, { post: "PUBLIC", collection: 1 }]) {
      const res = await call("PUT", path, bad);
      expect(res.status).toBe(400);
      expect(res.json.code).toBe("INVALID_INPUT");
    }
    expect((await call("GET", path)).json).toEqual({ post: "PUBLIC", collection: "PRIVATE" });

    expect((await call("PUT", path, { post: "FOLLOWERS", collection: "PUBLIC" })).json).toEqual({ post: "FOLLOWERS", collection: "PUBLIC" });
    expect((await call("GET", path)).json).toEqual({ post: "FOLLOWERS", collection: "PUBLIC" });
  });
});
