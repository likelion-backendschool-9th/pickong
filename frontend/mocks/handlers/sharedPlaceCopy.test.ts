import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import type { PlaceRow, PostRow } from "../fixtures/types.ts";
import { createRouter } from "../router.ts";
import { placeRoutes } from "./places.ts";

/** 남이 공유한 내 장소를 가져오면 내 복제본으로 저장 (#509). 백엔드 SharedCustomPlaceCopyIntegrationTest와 같은 동작인지 확인합니다. */
describe("남의 내 장소 가져오기 mock", () => {
  let server: Server;
  let base: string;
  const author = db.posts[0].authorId;
  let seq = 0;

  beforeAll(async () => {
    expect(author).not.toBe(ME_ID);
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

  /** 작성자의 내 장소(비공개)를 공개 게시물에 올림 */
  const sharedPlace = (): PlaceRow => {
    seq += 1;
    const place: PlaceRow = {
      id: `p-shared-${seq}`,
      name: "노을 벤치",
      address: "성수동",
      region: "성동구",
      lat: 37.5446,
      lng: 127.0525,
      category: "PARK",
      isCustom: true,
      ownerId: author,
      visibility: "PRIVATE",
      description: "산책길 끝",
      imageUrl: null,
      businessHours: null,
    };
    db.places.push(place);
    const post: PostRow = {
      ...structuredClone(db.posts[0]),
      id: `post-shared-${seq}`,
      visibility: "PUBLIC",
      photos: [{ ...db.posts[0].photos[0], placeId: place.id }],
    };
    db.posts.push(post);
    return place;
  };

  const save = (placeId: string) =>
    call("POST", "/api/v1/saved-places", { placeIds: [placeId], collectionIds: [], source: { type: "POST", refId: null, label: "게시물" } });
  const mine = async () => (await call("GET", "/api/v1/saved-places")).json as { id: string; place: { id: string; isCustom: boolean; visibility: string; name: string; category: string; description: string }; copiedFromPlaceId: string | null }[];
  const copiesOf = (placeId: string) => db.places.filter((p) => p.copiedFromPlaceId === placeId);

  it("내 비공개 복제본을 만들어 저장하고, 응답 · 원본 id(copiedFromPlaceId)는 원래 장소 기준이다", async () => {
    const place = sharedPlace();

    const saved = await save(place.id);

    expect(saved.status).toBe(200);
    expect(saved.json).toEqual({ createdPlaceIds: [place.id], linkedPlaceIds: [] });
    const [copy] = copiesOf(place.id);
    expect(copy).toMatchObject({ ownerId: ME_ID, isCustom: true, visibility: "PRIVATE", name: "노을 벤치", category: "PARK", description: "산책길 끝" });
    const row = (await mine()).find((s) => s.copiedFromPlaceId === place.id);
    expect(row?.place).toMatchObject({ id: copy.id, isCustom: true, visibility: "PRIVATE" });
    expect(place.ownerId).toBe(author);
  });

  it("다시 저장하면 같은 복제본에 연결한다(linked)", async () => {
    const place = sharedPlace();
    await save(place.id);

    const again = await save(place.id);

    expect(again.json).toEqual({ createdPlaceIds: [], linkedPlaceIds: [place.id] });
    expect(copiesOf(place.id)).toHaveLength(1);
    expect((await mine()).filter((s) => s.copiedFromPlaceId === place.id)).toHaveLength(1);
  });

  it("원본 장소 상세에도 내 저장 기록(복제본)이 보인다", async () => {
    const place = sharedPlace();
    await save(place.id);

    const detail = await call("GET", `/api/v1/places/${place.id}`);

    expect(detail.json.saved).toMatchObject({ place: { id: copiesOf(place.id)[0].id }, copiedFromPlaceId: place.id });
  });

  it("SYSTEM 장소는 복제하지 않는다", async () => {
    const system = db.places.find((p) => !p.isCustom && p.visibility === "PUBLIC")!;

    await save(system.id);

    expect(copiesOf(system.id)).toHaveLength(0);
    expect((await mine()).find((s) => s.place.id === system.id)?.copiedFromPlaceId).toBeNull();
  });
});
