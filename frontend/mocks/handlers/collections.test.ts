import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { createRouter } from "../router.ts";
import { placeRoutes } from "./places.ts";
import { authRoutes } from "./auth.ts";
import { paymentRoutes } from "./payments.ts";
import { creatorRoutes } from "./creator.ts";
import { userRoutes } from "./users.ts";
import { collections as collectionFixtures } from "../fixtures/collections.ts";

async function signIn(base: string, account: "seoyeon" | "jimin") {
  const provider = account === "seoyeon" ? "kakao" : "google";
  const start = await fetch(base + "/api/v1/auth/oauth2/authorization/" + provider);
  const stateCookie = start.headers.getSetCookie().find((c) => c.startsWith("pickong_oauth_state="))!.split(";")[0];
  const state = decodeURIComponent(stateCookie.split("=")[1]);
  const callback = new URL("/api/v1/auth/oauth2/callback/" + provider, base);
  callback.searchParams.set("state", state);
  callback.searchParams.set("code", "id:" + provider + "-" + account);
  const result = await fetch(callback, { headers: { cookie: stateCookie }, redirect: "manual" });
  return result.headers.getSetCookie().find((c) => c.startsWith("pickong_at="))!.split(";")[0];
}

/** 컬렉션 만들기 · 내 목록 mock (#283)이 백엔드 GET · POST /collections와 같은 계약 · 오류 코드인지 확인합니다. */
describe("컬렉션 만들기 · 내 목록 mock", () => {
  let server: Server;
  let base: string;
  let cookie: string;

  beforeAll(async () => {
    const router = createRouter([...placeRoutes, ...authRoutes, ...paymentRoutes, ...creatorRoutes]);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
    cookie = await signIn(base, "seoyeon");
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const call = async (method: string, path: string, body?: unknown, session = cookie) => {
    const response = await fetch(`${base}${path}`, {
      method,
      headers: { cookie: session, ...(body === undefined ? {} : { "Content-Type": "application/json" }) },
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

  it("내 목록: 내 것만 내가 정한 순서, 방금 만든 것이 맨 아래 (#584)", async () => {
    const created = await call("POST", "/api/v1/collections", { title: "맨 아래" });

    const list = (await call("GET", "/api/v1/collections")).json as { id: string; isMine: boolean }[];

    expect(list.at(-1)!.id).toBe(created.json.id);
    expect(list.every((c) => c.isMine)).toBe(true);
    const mine = db.collections.filter((c) => c.ownerId === ME_ID);
    const orders = list.map((c) => mine.find((m) => m.id === c.id)!.sortOrder!);
    expect(orders).toEqual([...orders].sort((a, b) => a - b));
  });
  it("판매 상태·가격 누락·미리보기·Mock 결제 계약", async () => {
    const seller = await signIn(base, "jimin");
    const before = db.purchases.length;
    const write = (method: string, path: string, body?: unknown) => call(method, path, body, seller);
    expect((await write("GET", "/api/v1/me/creator")).json).toMatchObject({ status: "APPROVED", feeRate: 0.3 });
    expect((await call("POST", "/api/v1/collections", { title: "denied", price: 500, visibility: "PUBLIC" })).json.code)
      .toBe("CREATOR_SELLING_NOT_ALLOWED");
    const initial = await write("POST", "/api/v1/collections", { title: "paid", price: 500, visibility: "PUBLIC" });
    expect(initial.json).toMatchObject({ saleStatus: "PAUSED", price: 500, isPurchased: false });
    const path = "/api/v1/collections/" + initial.json.id;
    expect((await write("PUT", path, { saleStatus: "ON_SALE" })).status).toBe(409);
    let count = 0;
    const publicIds = db.places.filter((p) => p.visibility === "PUBLIC").slice(0, 4).map((p) => p.id);
    for (const placeId of publicIds) {
      if (!db.savedPlaces.some((s) => s.ownerId === "u-jimin" && s.placeId === placeId)) {
        db.savedPlaces.push({ id: "sp-step5-" + ++count, ownerId: "u-jimin", placeId, collectionIds: [],
          visitStatus: "WANT_TO_GO", memo: "", savedAt: new Date().toISOString(), source: { type: "SEARCH", refId: null, label: "직접 저장" } });
      }
    }
    expect((await write("POST", path + "/items", { placeIds: publicIds })).status).toBe(200);
    expect((await write("PUT", path, { saleStatus: "ON_SALE" })).json).toMatchObject({ saleStatus: "ON_SALE", price: 500 });
    expect((await write("PUT", path, { price: 50000 })).json.saleStatus).toBe("ON_SALE");
    expect((await write("PUT", path, { saleStatus: "PAUSED" })).json).toMatchObject({ saleStatus: "PAUSED", price: 50000 });
    expect((await write("PUT", path, { saleStatus: "ON_SALE" })).json.saleStatus).toBe("ON_SALE");
    const preview = await call("GET", path, undefined, "");
    expect(preview.json).toMatchObject({ isMine: false, isLocked: true, isPurchased: false, canPurchase: false, lockedPlaceCount: 2 });
    expect(preview.json.places.map((p: { id: string }) => p.id)).toEqual(publicIds.slice(0, 2));
    expect(JSON.stringify(preview.json)).not.toContain(publicIds[2]);
    for (const target of [path + "/purchase", "/api/v1/payments/orders"]) {
      const result = await call("POST", target, { collectionId: initial.json.id });
      expect(result.status).toBe(409);
      expect(result.json.code).toBe("COLLECTION_PURCHASE_UNAVAILABLE");
    }
    const prepare = await call("POST", "/api/v1/payments/prepare", { purpose: "COLLECTION", targetId: initial.json.id });
    expect(prepare.status).toBe(200);
    expect(prepare.json).toMatchObject({ amount: 50000, status: "READY", purchaseId: null });
    const confirm = await call("POST", "/api/v1/payments/confirm", {
      orderId: prepare.json.orderId, paymentKey: "mock-confirm", amount: prepare.json.amount,
    });
    expect(confirm.status).toBe(409);
    expect(confirm.json.code).toBe("PAYMENT_FAILED");
    expect(db.purchases.length).toBe(before);
    expect((await write("PUT", path, { removePlaceIds: publicIds.slice(2) })).json.saleStatus).toBe("PAUSED");
    expect((await write("POST", path + "/items", { placeIds: publicIds.slice(2) })).json.saleStatus).toBe("PAUSED");
    expect((await write("PUT", path, { price: null, visibility: "PRIVATE" })).json).toMatchObject({ saleStatus: "FREE", price: null });
    expect((await call("GET", path, undefined, "")).status).toBe(404);
  });

  it.each([499, 501, 50100, 0, 550, 500.5, "500", true])("잘못된 가격 %j는 거절", async (price) => {
    const result = await call("POST", "/api/v1/collections", { title: "bad price", price, visibility: "PUBLIC" });
    expect(result.status).toBe(400);
    expect(result.json.code).toBe("INVALID_COLLECTION_PRICE");
  });

});

/** 컬렉션 장소 담기 · 순서 바꾸기 mock (#287 · #289)이 백엔드와 같은 규칙 · 오류 코드인지 확인합니다. */
describe("컬렉션 장소 담기 · 순서 바꾸기 mock", () => {
  let server: Server;
  let base: string;
  let cookie: string;

  beforeAll(async () => {
    const router = createRouter([...placeRoutes, ...authRoutes, ...paymentRoutes, ...creatorRoutes]);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
    cookie = await signIn(base, "seoyeon");
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const call = async (method: string, path: string, body?: unknown, session = cookie) => {
    const response = await fetch(`${base}${path}`, {
      method,
      headers: { cookie: session, ...(body === undefined ? {} : { "Content-Type": "application/json" }) },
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

  it("유료 컬렉션 별점은 구매를 유지한 사람만 남기고, 카드에 평균과 판매 수를 넣는다", async () => {
    const id = "c-jimin-hidden";
    const purchaseId = "pur-rating-test";
    const before = await call("GET", `/api/v1/collections/${id}`);
    expect(before.json).toMatchObject({ salesCount: 3, ratingCount: 0, ratingAverage: null, myRating: null });

    const denied = await call("PUT", `/api/v1/collections/${id}/rating`, { score: 4 });
    const fraction = await call("PUT", `/api/v1/collections/${id}/rating`, { score: 4.5 });
    const freeId = (await call("POST", "/api/v1/collections", { title: "무료 별점" })).json.id as string;
    const free = await call("PUT", `/api/v1/collections/${freeId}/rating`, { score: 5 });
    expect([denied.status, denied.json.code]).toEqual([403, "RATING_REQUIRES_PURCHASE"]);
    expect([fraction.status, fraction.json.code]).toEqual([400, "INVALID_RATING"]);
    expect([free.status, free.json.code]).toEqual([400, "RATING_PAID_ONLY"]);

    db.purchases.push({
      id: purchaseId, userId: ME_ID, collectionId: id, amount: 1900, method: "CARD",
      purchasedAt: new Date().toISOString(), status: "PAID",
    });
    try {
      const first = await call("PUT", `/api/v1/collections/${id}/rating`, { score: 4 });
      const second = await call("PUT", `/api/v1/collections/${id}/rating`, { score: 2 });
      const detail = await call("GET", `/api/v1/collections/${id}`);
      expect(first.json).toMatchObject({ score: 4, ratingCount: 1, ratingAverage: 4, salesCount: 4 });
      expect(second.json).toMatchObject({ score: 2, ratingCount: 1, ratingAverage: 2, salesCount: 4 });
      expect(detail.json.myRating).toBe(2);
    } finally {
      db.purchases = db.purchases.filter((p) => p.id !== purchaseId);
      db.ratings = db.ratings.filter((r) => !(r.collectionId === id && r.userId === ME_ID));
    }
  });
});

/** 내 컬렉션 순서 mock (#585)이 백엔드 PUT /collections/reorder (#584)와 같은 규칙 · 오류 코드인지 확인합니다. */
describe("내 컬렉션 순서 mock", () => {
  let server: Server;
  let base: string;
  let cookie: string;

  beforeAll(async () => {
    const router = createRouter([...placeRoutes, ...authRoutes, ...paymentRoutes, ...creatorRoutes, ...userRoutes]);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
    cookie = await signIn(base, "seoyeon");
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const call = async (method: string, path: string, body?: unknown) => {
    const response = await fetch(`${base}${path}`, {
      method,
      headers: { cookie, ...(body === undefined ? {} : { "Content-Type": "application/json" }) },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : undefined };
  };
  const ids = (list: { id: string }[]) => list.map((c) => c.id);
  const myList = async () => ids((await call("GET", "/api/v1/collections")).json);

  it("예시 컬렉션은 최근에 만든 순서이고, 새 컬렉션은 맨 아래에 붙는다", async () => {
    const before = await myList();
    // 앞 테스트에서 만든 컬렉션은 맨 아래에 붙어 있으므로 예시 데이터(seed)만 비교
    const seeds = collectionFixtures.filter((c) => c.ownerId === ME_ID && !c.hiddenAt);
    const newest = [...seeds].sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    expect(before.slice(0, seeds.length)).toEqual(ids(newest));

    const created = await call("POST", "/api/v1/collections", { title: "맨 아래" });

    expect(await myList()).toEqual([...before, created.json.id]);
  });

  it("보낸 컬렉션을 앞에, 보내지 않은 컬렉션은 기존 순서대로 뒤에. 남의 것 · 없는 id · 중복은 건너뜀", async () => {
    const before = await myList();
    const [a, b, c] = before;
    const others = db.collections.find((col) => col.ownerId !== ME_ID)!;

    const res = await call("PUT", "/api/v1/collections/reorder", { collectionIds: [c, others.id, "none", c, a] });

    const expected = [c, a, ...before.filter((id) => id !== c && id !== a)];
    expect(res.status).toBe(200);
    expect(ids(res.json)).toEqual(expected);
    expect(b).toBe(expected[2]);
    expect(await myList()).toEqual(expected);
  });

  it("프로필 컬렉션 탭도 같은 순서", async () => {
    const [first, ...rest] = await myList();
    await call("PUT", "/api/v1/collections/reorder", { collectionIds: [...rest, first] });

    const profile = await call("GET", "/api/v1/users/seoyeon/collections");

    expect(ids(profile.json)).toEqual([...rest, first]);
  });

  it("관리자 숨김 컬렉션은 목록에 없고, 순서를 저장하면 뒤로 간다", async () => {
    const hidden = db.collections.find((c) => c.ownerId === ME_ID && !c.hiddenAt)!;
    hidden.hiddenAt = new Date().toISOString();
    try {
      const visible = await myList();
      expect(visible).not.toContain(hidden.id);

      await call("PUT", "/api/v1/collections/reorder", { collectionIds: visible });

      const mine = db.collections.filter((c) => c.ownerId === ME_ID);
      expect(hidden.sortOrder).toBe(mine.length - 1);
    } finally {
      hidden.hiddenAt = null;
    }
  });

  it("빈 목록은 400 NO_COLLECTION_SELECTED", async () => {
    const res = await call("PUT", "/api/v1/collections/reorder", { collectionIds: [] });

    expect([res.status, res.json.code]).toEqual([400, "NO_COLLECTION_SELECTED"]);
  });
});
