import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { createRouter } from "../router.ts";
import { placeRoutes } from "./places.ts";

/**
 * 저장 API의 컬렉션 필드 (#548). 백엔드 SavedPlaceController와 같이 값이 있으면 400 COLLECTION_LINK_NOT_SUPPORTED이고 아무것도 저장하지 않습니다.
 * 컬렉션 담기는 저장 뒤 POST /collections/{id}/items로 합니다.
 */
describe("저장 API의 컬렉션 필드 mock", () => {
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

  const call = async (method: string, path: string, body: unknown) => {
    const response = await fetch(`${base}${path}`, {
      method,
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : undefined };
  };

  const myCollection = () => db.collections.find((c) => c.ownerId === ME_ID)!;
  /** 아직 내 지도에 없는 공개 장소 */
  const unsavedPlace = () =>
    db.places.find((p) => p.visibility === "PUBLIC" && !db.savedPlaces.some((s) => s.ownerId === ME_ID && s.placeId === p.id))!;
  const mySavedRows = () => db.savedPlaces.filter((s) => s.ownerId === ME_ID).length;

  it("저장하면서 컬렉션을 보내면 400이고 장소도 저장하지 않는다", async () => {
    const before = mySavedRows();

    const res = await call("POST", "/api/v1/saved-places", { placeIds: [unsavedPlace().id], collectionIds: [myCollection().id] });

    expect(res.status).toBe(400);
    expect(res.json.code).toBe("COLLECTION_LINK_NOT_SUPPORTED");
    expect(mySavedRows()).toBe(before);
  });

  it("컬렉션 없이(빈 목록) 저장하면 내 지도에만 저장된다", async () => {
    const place = unsavedPlace();

    const res = await call("POST", "/api/v1/saved-places", { placeIds: [place.id], collectionIds: [] });

    expect(res.status).toBe(200);
    expect(res.json).toEqual({ createdPlaceIds: [place.id], linkedPlaceIds: [] });
    expect(db.savedPlaces.find((s) => s.ownerId === ME_ID && s.placeId === place.id)?.collectionIds).toEqual([]);
  });

  it("저장 장소 수정으로 컬렉션을 바꾸려 하면 400", async () => {
    const saved = db.savedPlaces.find((s) => s.ownerId === ME_ID)!;

    for (const field of ["addCollectionIds", "setCollectionIds", "removeCollectionIds"]) {
      const res = await call("PATCH", "/api/v1/saved-places", { ids: [saved.id], [field]: [myCollection().id] });
      expect(res.status, field).toBe(400);
      expect(res.json.code, field).toBe("COLLECTION_LINK_NOT_SUPPORTED");
    }
  });
});
