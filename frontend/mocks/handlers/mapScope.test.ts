import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { canView, db, findPlace, postPlaceIds } from "../db.ts";
import { createRouter } from "../router.ts";
import { accountRoutes } from "./account.ts";
import { postRoutes } from "./posts.ts";

/** 지도 표시 범위 mock (#300)이 백엔드 GET · PATCH /me/map-settings, GET /feeds/places/in-bounds와 같은 계약인지 확인합니다. */
describe("지도 표시 범위 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter([...accountRoutes, ...postRoutes]);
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

  it("설정: 기본은 MINE_AND_FEED, 정확한 값만 바꾸고 그 밖에는 400 INVALID_INPUT", async () => {
    expect((await call("GET", "/api/v1/me/map-settings")).json).toEqual({ mapScope: "MINE_AND_FEED" });

    expect((await call("PATCH", "/api/v1/me/map-settings", { mapScope: "ALL" })).json).toEqual({ mapScope: "ALL" });
    for (const bad of [{ mapScope: "all" }, { mapScope: 1 }, { mapScope: null }, {}]) {
      const res = await call("PATCH", "/api/v1/me/map-settings", bad);
      expect(res.status).toBe(400);
      expect(res.json.code).toBe("INVALID_INPUT");
    }
    expect((await call("GET", "/api/v1/me/map-settings")).json).toEqual({ mapScope: "ALL" });

    await call("PATCH", "/api/v1/me/map-settings", { mapScope: "MINE_AND_FEED" });
  });

  it("게시물 장소: 내가 볼 수 있는 게시물에 올라간, 화면 범위 안의 장소만 장소별로 (postIds 최신순)", async () => {
    const readable = db.posts.filter((p) => canView(p.authorId, p.visibility));
    const placeId = readable.flatMap((p) => p.photos).find((ph) => ph.placeId)?.placeId;
    expect(placeId).toBeDefined();
    const place = findPlace(placeId!)!;
    const bbox = [place.lng - 0.01, place.lat - 0.01, place.lng + 0.01, place.lat + 0.01].join(",");

    const res = await call("GET", `/api/v1/feeds/places/in-bounds?bbox=${bbox}`);

    expect(res.status).toBe(200);
    const found = res.json.find((fp: { place: { id: string } }) => fp.place.id === place.id);
    const expected = readable
      .filter((p) => postPlaceIds(p).includes(place.id))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      .map((p) => p.id);
    expect(found).toEqual({ place: expect.objectContaining({ id: place.id }), postIds: expected, postCount: expected.length });
    for (const fp of res.json as { place: { lat: number; lng: number } }[]) {
      expect(Math.abs(fp.place.lat - place.lat)).toBeLessThanOrEqual(0.01);
      expect(Math.abs(fp.place.lng - place.lng)).toBeLessThanOrEqual(0.01);
    }
  });

  it("텍스트(NOTE) 항목에만 붙인 장소도 게시물 장소로 셈 (백엔드 feed_places처럼), 피드 지도도 같음", async () => {
    const place = db.places.find((p) => p.visibility === "PUBLIC")!;
    const created = await call("POST", "/api/v1/feeds", {
      content: "텍스트만 있는 글",
      visibility: "PUBLIC",
      items: [{ type: "NOTE", placeId: place.id, text: "여기 좋아요" }],
    });
    expect(created.status).toBe(200);
    const postId = created.json.id as string;
    try {
      const bbox = [place.lng - 0.001, place.lat - 0.001, place.lng + 0.001, place.lat + 0.001].join(",");
      const inBounds = await call("GET", `/api/v1/feeds/places/in-bounds?bbox=${bbox}`);
      const found = inBounds.json.find((fp: { place: { id: string } }) => fp.place.id === place.id);
      expect(found?.postIds).toContain(postId);

      const feedMap = await call("GET", "/api/v1/feeds/places?tab=following");
      const onFeedMap = feedMap.json.find((fp: { place: { id: string } }) => fp.place.id === place.id);
      expect(onFeedMap?.postIds).toContain(postId);
    } finally {
      db.posts = db.posts.filter((p) => p.id !== postId);
    }
  });

  it("볼 수 없는 게시물(남의 나만 보기)의 장소는 빠짐", async () => {
    const hidden = db.posts.find((p) => !canView(p.authorId, p.visibility) && p.photos.some((ph) => ph.placeId));
    if (!hidden) return;
    const placeId = hidden.photos.find((ph) => ph.placeId)!.placeId!;
    const place = findPlace(placeId)!;
    const bbox = [place.lng - 0.001, place.lat - 0.001, place.lng + 0.001, place.lat + 0.001].join(",");

    const res = await call("GET", `/api/v1/feeds/places/in-bounds?bbox=${bbox}`);

    const found = res.json.find((fp: { place: { id: string } }) => fp.place.id === placeId);
    expect(found?.postIds ?? []).not.toContain(hidden.id);
  });

  it("bbox가 없거나 틀리면 400 INVALID_INPUT, 한 변이 16km를 넘으면 400 BOUNDS_TOO_LARGE", async () => {
    for (const bad of ["", "?bbox=127.0,37.5,127.1", "?bbox=a,b,c,d", "?bbox=127.1,37.5,127.0,37.6"]) {
      const res = await call("GET", `/api/v1/feeds/places/in-bounds${bad}`);
      expect(res.status).toBe(400);
      expect(res.json.code).toBe("INVALID_INPUT");
    }
    const tooLarge = await call("GET", "/api/v1/feeds/places/in-bounds?bbox=126.0,37.0,128.0,38.0");
    expect(tooLarge.status).toBe(400);
    expect(tooLarge.json.code).toBe("BOUNDS_TOO_LARGE");
  });
});
