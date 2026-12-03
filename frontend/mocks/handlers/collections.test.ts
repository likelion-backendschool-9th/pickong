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

/** 컬렉션 장소 담기 · 순서 바꾸기 mock (#287 · #289)이 백엔드와 같은 규칙 · 오류 코드인지 확인합니다. */
describe("컬렉션 장소 담기 · 순서 바꾸기 mock", () => {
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

  const mySavedPlaceIds = () => db.savedPlaces.filter((s) => s.ownerId === ME_ID).map((s) => s.placeId);
  const newCollection = async () => (await call("POST", "/api/v1/collections", { title: "담기 확인" })).json.id as string;
  const placesOf = async (id: string) =>
    ((await call("GET", `/api/v1/collections/${id}`)).json.places as { id: string }[]).map((p) => p.id);

  it("담기: 보낸 순서대로 맨 뒤에 담고, 이미 담긴 장소는 건너뛰며 장소 수를 돌려준다", async () => {
    const [a, b, c] = mySavedPlaceIds();
    const id = await newCollection();

    const first = await call("POST", `/api/v1/collections/${id}/items`, { placeIds: [b, a] });
    const second = await call("POST", `/api/v1/collections/${id}/items`, { placeIds: [a, c, c] });

    expect(first.status).toBe(200);
    expect(first.json).toMatchObject({ id, placeCount: 2 });
    expect(second.json.placeCount).toBe(3);
    expect(await placesOf(id)).toEqual([b, a, c]);
  });

  it("담기: 저장하지 않은 장소가 하나라도 섞이면 400 PLACE_NOT_SAVED, 아무것도 담지 않음", async () => {
    const [a] = mySavedPlaceIds();
    const notSaved = db.places.find((p) => !mySavedPlaceIds().includes(p.id))!.id;
    const id = await newCollection();

    const res = await call("POST", `/api/v1/collections/${id}/items`, { placeIds: [a, notSaved] });

    expect(res.status).toBe(400);
    expect(res.json.code).toBe("PLACE_NOT_SAVED");
    expect(await placesOf(id)).toEqual([]);
  });

  it.each([
    [{}, "NO_PLACE_SELECTED"],
    [{ placeIds: [] }, "NO_PLACE_SELECTED"],
    [{ placeIds: Array.from({ length: 101 }, (_, i) => `p-${i}`) }, "TOO_MANY_PLACES"],
  ])("담기: %j → 400 %s", async (body, code) => {
    const id = await newCollection();

    const res = await call("POST", `/api/v1/collections/${id}/items`, body);

    expect(res.status).toBe(400);
    expect(res.json.code).toBe(code);
  });

  it("담기 · 순서 바꾸기: 남의 컬렉션은 403 COLLECTION_NOT_OWNER", async () => {
    const [a] = mySavedPlaceIds();
    const others = db.collections.find((c) => c.ownerId !== ME_ID && c.visibility === "PUBLIC")!;

    const add = await call("POST", `/api/v1/collections/${others.id}/items`, { placeIds: [a] });
    const reorder = await call("PUT", `/api/v1/collections/${others.id}/items/reorder`, { placeIds: [a] });

    expect([add.status, add.json.code]).toEqual([403, "COLLECTION_NOT_OWNER"]);
    expect([reorder.status, reorder.json.code]).toEqual([403, "COLLECTION_NOT_OWNER"]);
  });

  it("순서 바꾸기: 보낸 장소를 앞에, 보내지 않은 장소는 기존 순서대로 뒤에. 없는 장소 · 중복은 건너뜀", async () => {
    const [a, b, c] = mySavedPlaceIds();
    const id = await newCollection();
    await call("POST", `/api/v1/collections/${id}/items`, { placeIds: [a, b, c] });

    const res = await call("PUT", `/api/v1/collections/${id}/items/reorder`, { placeIds: [c, "p-none", c, a] });

    expect(res.status).toBe(200);
    expect(res.json.placeCount).toBe(3);
    expect(await placesOf(id)).toEqual([c, a, b]);
  });

  it("순서 바꾸기: 빈 목록은 400 NO_PLACE_SELECTED", async () => {
    const id = await newCollection();

    const res = await call("PUT", `/api/v1/collections/${id}/items/reorder`, { placeIds: [] });

    expect([res.status, res.json.code]).toEqual([400, "NO_PLACE_SELECTED"]);
  });

  it("컬렉션에서 뺀 뒤 다시 담으면 맨 뒤에 붙는다", async () => {
    const [a, b] = mySavedPlaceIds();
    const id = await newCollection();
    await call("POST", `/api/v1/collections/${id}/items`, { placeIds: [a, b] });

    await call("PUT", `/api/v1/collections/${id}`, { removePlaceIds: [a] });
    await call("POST", `/api/v1/collections/${id}/items`, { placeIds: [a] });

    expect(await placesOf(id)).toEqual([b, a]);
  });
});
