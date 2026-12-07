import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { db } from "../db.ts";
import { createRouter } from "../router.ts";
import { placeRoutes } from "./places.ts";

/** GET /places/search mock이 백엔드처럼 최대 20곳, 자음 한 글자는 빈 목록, 지도 중심이 있으면 가까운 곳 먼저인지 확인합니다 (#432 · #521). */
describe("장소 검색 mock", () => {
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

  /** 테스트에서 추가한 장소. 같은 mock DB를 쓰는 다음 테스트에 남지 않게 지웁니다. */
  const ADDED_ID_PREFIX = "p-limit-";
  afterEach(() => {
    for (let i = db.places.length - 1; i >= 0; i -= 1) {
      if (db.places[i].id.startsWith(ADDED_ID_PREFIX)) db.places.splice(i, 1);
    }
  });

  const search = async (q: string, center?: { lat: number; lng: number }) => {
    const near = center ? `&lat=${center.lat}&lng=${center.lng}` : "";
    const response = await fetch(`${base}/api/v1/places/search?q=${encodeURIComponent(q)}${near}`);
    return { status: response.status, json: (await response.json()) as { name: string }[] };
  };

  const template = () => db.places.find((p) => !p.isCustom && p.visibility === "PUBLIC" && p.category === "CAFE")!;

  it("최대 20곳 (#521)", async () => {
    for (let i = 0; i < 25; i += 1) db.places.push({ ...template(), id: `${ADDED_ID_PREFIX}${i}`, name: `개수제한카페${i}` });

    const found = await search("개수제한카페");

    expect(found.status).toBe(200);
    expect(found.json).toHaveLength(20);
  });

  it("lat · lng를 보내면 가까운 포함 일치가 멀리 있는 앞부분 일치보다 먼저, 안 보내면 일치 단계 순 (#521)", async () => {
    const add = (id: string, name: string, lat: number) => db.places.push({ ...template(), id: ADDED_ID_PREFIX + id, name, lat, lng: 131 });
    add("far", "온유국밥대전점", 11);
    add("near", "근처온유국밥", 10);

    expect((await search("온유국밥", { lat: 10, lng: 131 })).json.map((p) => p.name)).toEqual(["근처온유국밥", "온유국밥대전점"]);
    expect((await search("온유국밥")).json.map((p) => p.name)).toEqual(["온유국밥대전점", "근처온유국밥"]);
  });

  it("자음 한 글자는 200 빈 목록, 한 음절 · 영문 한 글자는 검색한다", async () => {
    expect((await search("ㅂ")).json).toEqual([]);
    expect((await search("ㅆ")).json).toEqual([]);
    expect((await search("카")).json.length).toBeGreaterThan(0);
    expect((await search("a")).status).toBe(200);
  });
});
