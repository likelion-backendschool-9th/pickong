import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { createRouter } from "../router.ts";
import { placeRoutes } from "./places.ts";

/** 컬렉션 만들기 · 내 목록 mock (#283)이 백엔드 GET · POST /collections와 같은 계약 · 오류 코드인지 확인합니다. */
describe("컬렉션 만들기 · 내 목록 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter(placeRoutes);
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

  it("201: 이름 앞뒤 공백을 지우고, 이름만 보내면 비공개 · GREEN, 빈 설명은 null", async () => {
    const created = await call("POST", "/api/v1/collections", { title: "  제주 노을  " });

    expect(created.status).toBe(201);
    expect(created.json).toMatchObject({
      title: "제주 노을",
      description: null,
      visibility: "PRIVATE",
      pinColor: "GREEN",
      placeCount: 0,
      coverImageUrl: null,
      isMine: true,
      price: null,
      isLocked: false,
    });
  });

  it("보낸 공개 범위 · 핀 색을 그대로 쓴다", async () => {
    const created = await call("POST", "/api/v1/collections", {
      title: "성수 카페",
      description: "조용한 곳",
      visibility: "PUBLIC",
      pinColor: "BROWN",
    });

    expect(created.json).toMatchObject({ description: "조용한 곳", visibility: "PUBLIC", pinColor: "BROWN" });
  });

  it.each([
    [{}, "NO_TITLE"],
    [{ title: "   " }, "NO_TITLE"],
    [{ title: "가".repeat(31) }, "TITLE_TOO_LONG"],
    [{ title: "a", description: "가".repeat(201) }, "DESCRIPTION_TOO_LONG"],
    [{ title: "a", visibility: "FRIENDS" }, "INVALID_VISIBILITY"],
    [{ title: "a", pinColor: "RED" }, "INVALID_PIN_COLOR"],
  ])("400: %j → %s, 저장하지 않음", async (body, code) => {
    const before = db.collections.length;

    const res = await call("POST", "/api/v1/collections", body);

    expect(res.status).toBe(400);
    expect(res.json.code).toBe(code);
    expect(db.collections.length).toBe(before);
  });

  it("이름은 30자(코드 포인트)까지 받는다", async () => {
    const res = await call("POST", "/api/v1/collections", { title: "😀".repeat(30) });

    expect(res.status).toBe(201);
  });

  it("내 목록: 내 것만 최신순, 방금 만든 것이 맨 앞", async () => {
    const created = await call("POST", "/api/v1/collections", { title: "맨 앞" });

    const list = (await call("GET", "/api/v1/collections")).json as { id: string; isMine: boolean }[];

    expect(list[0].id).toBe(created.json.id);
    expect(list.every((c) => c.isMine)).toBe(true);
    const mine = db.collections.filter((c) => c.ownerId === ME_ID);
    const times = list.map((c) => mine.find((m) => m.id === c.id)!.createdAt);
    expect(times).toEqual([...times].sort().reverse());
  });
});
