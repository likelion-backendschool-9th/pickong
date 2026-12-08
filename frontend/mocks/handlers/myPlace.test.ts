import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import type { PostRow } from "../fixtures/types.ts";
import { createRouter } from "../router.ts";
import { myPlaceRoutes } from "./myPlaces.ts";
import { placeRoutes } from "./places.ts";

/** 내 장소 만들기 mock (#312)이 백엔드 POST /places와 같은 계약 · 오류 코드인지 확인합니다. */
describe("내 장소 만들기 mock", () => {
  let server: Server;
  let base: string;

  beforeAll(async () => {
    const router = createRouter([...placeRoutes, ...myPlaceRoutes]);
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

  const valid = { name: "노을 벤치", lat: 37.5446, lng: 127.0525, category: "CAFE", description: "산책길 끝" };

  it("201: 비공개 내 장소를 만들고 내 지도에 저장한다 (응답 PlaceDto + savedPlaceId)", async () => {
    const created = await call("POST", "/api/v1/places", valid);

    expect(created.status).toBe(201);
    expect(created.json).toMatchObject({ name: "노을 벤치", category: "CAFE", isCustom: true, visibility: "PRIVATE", imageUrl: null });
    expect(created.json.savedPlaceId).toEqual(expect.any(String));
    const saved = (await call("GET", "/api/v1/saved-places")).json.find((s: { id: string }) => s.id === created.json.savedPlaceId);
    expect(saved).toMatchObject({ place: { id: created.json.id }, source: { type: "CUSTOM" }, photo: null });
  });

  it("목록(#506): 내가 만든 장소만 최신순으로 나온다", async () => {
    const older = await call("POST", "/api/v1/places", { ...valid, name: "목록 먼저 만든 장소" });
    const newer = await call("POST", "/api/v1/places", { ...valid, name: "목록 나중에 만든 장소" });

    const list = await call("GET", "/api/v1/me/places");

    expect(list.status).toBe(200);
    const ids = (list.json as { id: string }[]).map((p) => p.id);
    expect(ids.indexOf(newer.json.id)).toBeLessThan(ids.indexOf(older.json.id));
    expect(ids[0]).toBe(newer.json.id);
    expect((list.json as { isCustom: boolean }[]).every((p) => p.isCustom)).toBe(true);
    const mine = new Set(db.places.filter((p) => p.isCustom && p.ownerId === ME_ID).map((p) => p.id));
    expect(ids.every((id) => mine.has(id))).toBe(true);
  });

  it("공개 범위 · 사진 주소를 보내도 비공개 · 사진 없음", async () => {
    const created = await call("POST", "/api/v1/places", { ...valid, visibility: "PUBLIC", imageUrl: "blob:http://x/1" });

    expect(created.json).toMatchObject({ visibility: "PRIVATE", imageUrl: null });
  });

  it("수정에 공개 범위를 보내도 바꾸지 않고 비공개 그대로 (#312)", async () => {
    const created = await call("POST", "/api/v1/places", valid);

    const updated = await call("PATCH", `/api/v1/places/${created.json.id}`, { name: "새 이름", visibility: "PUBLIC" });

    expect(updated.status).toBe(200);
    expect(updated.json).toMatchObject({ name: "새 이름", visibility: "PRIVATE" });
  });

  it("수정(#507): 보낸 값만 바꾸고, 이름은 40자까지, 빈 설명은 지운다", async () => {
    const created = await call("POST", "/api/v1/places", valid);
    const path = `/api/v1/places/${created.json.id}`;

    const renamed = await call("PATCH", path, { name: "가".repeat(40) });
    expect(renamed.status).toBe(200);
    expect(renamed.json).toMatchObject({ name: "가".repeat(40), category: "CAFE", description: "산책길 끝" });

    const cleared = await call("PATCH", path, { description: "  " });
    expect(cleared.json.description).toBeNull();
  });

  it("수정(#507): 입력 오류는 등록과 같은 코드로 400이고, 아무것도 바뀌지 않는다", async () => {
    const created = await call("POST", "/api/v1/places", valid);
    const path = `/api/v1/places/${created.json.id}`;

    for (const [body, code] of [
      [{ name: "  " }, "SUBMISSION_NAME_REQUIRED"],
      [{ name: "가".repeat(41) }, "NAME_TOO_LONG"],
      [{ category: "" }, "CATEGORY_REQUIRED"],
      [{ category: "NOPE" }, "INVALID_CATEGORY"],
      [{ name: "바뀌면 안 되는 이름", description: "가".repeat(201) }, "DESCRIPTION_TOO_LONG"],
    ] as const) {
      const response = await call("PATCH", path, body);
      expect(response.status).toBe(400);
      expect(response.json.code).toBe(code);
    }
    const list = await call("GET", "/api/v1/me/places");
    expect((list.json as { id: string; name: string }[]).find((p) => p.id === created.json.id)?.name).toBe(valid.name);
  });

  it("수정(#507): 남의 장소 · SYSTEM 장소 · 없는 id는 404", async () => {
    const system = db.places.find((p) => !p.isCustom)!;
    expect((await call("PATCH", `/api/v1/places/${system.id}`, { name: "바꾼 이름" })).status).toBe(404);
    expect((await call("PATCH", "/api/v1/places/no-such-place", { name: "바꾼 이름" })).status).toBe(404);
  });

  it("삭제(#508): 204. 내 지도 · 컬렉션 순서에서 빠지고, 게시물은 남은 채 장소만 비워지며, 일정에서 빠진다", async () => {
    const created = await call("POST", "/api/v1/places", valid);
    const placeId: string = created.json.id;
    const kept = db.places.find((p) => !p.isCustom)!.id;
    const post: PostRow = {
      id: "post-508", authorId: ME_ID, photos: [{ url: "/x.jpg", placeId }], content: "산책", visibility: "PUBLIC",
      items: [{ type: "PHOTO", url: "/x.jpg", placeId, caption: null }, { type: "NOTE", placeId, text: "노을" }],
      likeCount: 0, likedByMe: false, bookmarkedByMe: false, createdAt: new Date().toISOString(),
    };
    db.posts.push(post);
    const plan = { id: "plan-508", ownerId: ME_ID, title: "산책", date: "2026-12-08", region: "", memo: "", status: "DONE" as const,
      items: [{ id: "i1", placeId: kept, fixedTime: null, visited: true }, { id: "i2", placeId, fixedTime: null, visited: true }] };
    db.plans.push(plan);
    const collection = db.collections[0];
    const order = collection.placeOrder;
    collection.placeOrder = [placeId, kept];
    try {
      expect((await call("DELETE", `/api/v1/places/${placeId}`)).status).toBe(204);

      expect(db.places.some((p) => p.id === placeId)).toBe(false);
      expect(db.savedPlaces.some((s) => s.placeId === placeId)).toBe(false);
      expect(collection.placeOrder).toEqual([kept]);
      expect(db.posts.find((p) => p.id === post.id)).toMatchObject({
        content: "산책",
        photos: [{ placeId: null }],
        items: [{ type: "PHOTO", placeId: null }, { type: "NOTE", placeId: null, text: "노을" }],
      });
      expect(plan.items.map((item) => item.placeId)).toEqual([kept]);
      expect((await call("DELETE", `/api/v1/places/${placeId}`)).status).toBe(404);
    } finally {
      db.posts = db.posts.filter((p) => p.id !== post.id);
      db.plans = db.plans.filter((p) => p.id !== plan.id);
      collection.placeOrder = order;
    }
  });

  it("삭제(#508): 남의 장소 · SYSTEM 장소 · 없는 id는 404이고, 남이 가져간 복제본은 남는다", async () => {
    const system = db.places.find((p) => !p.isCustom)!;
    expect((await call("DELETE", `/api/v1/places/${system.id}`)).status).toBe(404);
    expect((await call("DELETE", "/api/v1/places/no-such-place")).status).toBe(404);

    const created = await call("POST", "/api/v1/places", valid);
    const other = db.users.find((u) => u.id !== ME_ID)!.id;
    const copy = { ...db.places.find((p) => p.id === created.json.id)!, id: "p-copy-508", ownerId: other, copiedFromPlaceId: created.json.id };
    db.places.push(copy);
    try {
      expect((await call("DELETE", `/api/v1/places/${copy.id}`)).status).toBe(404);
      expect((await call("DELETE", `/api/v1/places/${created.json.id}`)).status).toBe(204);
      expect(db.places.some((p) => p.id === copy.id)).toBe(true);
    } finally {
      db.places = db.places.filter((p) => p.id !== copy.id);
    }
  });

  it("만든 사람은 비공개 장소 상세를 연다", async () => {
    const created = await call("POST", "/api/v1/places", valid);

    const detail = await call("GET", `/api/v1/places/${created.json.id}`);

    expect(detail.status).toBe(200);
    expect(detail.json.place.visibility).toBe("PRIVATE");
  });

  it("입력 오류는 백엔드와 같은 코드로 400", async () => {
    const cases: [Record<string, unknown>, string][] = [
      [{ ...valid, name: " " }, "SUBMISSION_NAME_REQUIRED"],
      [{ ...valid, name: "가".repeat(41) }, "NAME_TOO_LONG"],
      [{ ...valid, category: undefined }, "CATEGORY_REQUIRED"],
      [{ ...valid, category: "NOPE" }, "INVALID_CATEGORY"],
      [{ ...valid, description: "가".repeat(201) }, "DESCRIPTION_TOO_LONG"],
      [{ ...valid, lat: undefined }, "INVALID_COORDINATES"],
      [{ ...valid, lat: 91 }, "INVALID_COORDINATES"],
    ];
    for (const [body, code] of cases) {
      const result = await call("POST", "/api/v1/places", body);
      expect([result.status, result.json.code]).toEqual([400, code]);
    }
  });

  it("남의 비공개 장소는 404지만, 내가 볼 수 있는 게시물에 올라가 있으면 게시물 공개 범위를 따라 열린다 (#312)", async () => {
    const other = db.users.find((u) => u.id !== ME_ID)!.id;
    const place = { ...db.places.find((p) => !p.isCustom)!, id: "p-others-private", isCustom: true, ownerId: other, visibility: "PRIVATE" as const };
    db.places.push(place);
    const post: PostRow = { id: "post-312", authorId: other, photos: [{ url: "/x.jpg", placeId: place.id }], content: "", visibility: "PRIVATE",
      likeCount: 0, likedByMe: false, bookmarkedByMe: false, createdAt: new Date().toISOString() };
    try {
      expect((await call("GET", `/api/v1/places/${place.id}`)).status).toBe(404);
      db.posts.push(post);
      expect((await call("GET", `/api/v1/places/${place.id}`)).status).toBe(404); // 나만 보기 게시물
      post.visibility = "PUBLIC";
      expect((await call("GET", `/api/v1/places/${place.id}`)).status).toBe(200);
      expect((await call("POST", "/api/v1/saved-places", { placeIds: [place.id], collectionIds: [] })).status).toBe(200);
    } finally {
      db.posts = db.posts.filter((p) => p.id !== post.id);
      db.places = db.places.filter((p) => p.id !== place.id);
      db.savedPlaces = db.savedPlaces.filter((s) => s.placeId !== place.id);
    }
  });
});
