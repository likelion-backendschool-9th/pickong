import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { db } from "../db.ts";
import { createRouter } from "../router.ts";
import { placeRoutes } from "./places.ts";

/** GET /places/search mock이 백엔드처럼 최대 8곳이고 자음 한 글자는 빈 목록인지 확인합니다 (#432). */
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

  const search = async (q: string) => {
    const response = await fetch(`${base}/api/v1/places/search?q=${encodeURIComponent(q)}`);
    return { status: response.status, json: (await response.json()) as { name: string }[] };
  };

  it("최대 8곳", async () => {
    const template = db.places.find((p) => !p.isCustom && p.visibility === "PUBLIC" && p.category === "CAFE")!;
    for (let i = 0; i < 12; i += 1) db.places.push({ ...template, id: `${ADDED_ID_PREFIX}${i}`, name: `개수제한카페${i}` });

    const found = await search("개수제한카페");

    expect(found.status).toBe(200);
    expect(found.json).toHaveLength(8);
  });

  it("자음 한 글자는 200 빈 목록, 한 음절 · 영문 한 글자는 검색한다", async () => {
    expect((await search("ㅂ")).json).toEqual([]);
    expect((await search("ㅆ")).json).toEqual([]);
    expect((await search("카")).json.length).toBeGreaterThan(0);
    expect((await search("a")).status).toBe(200);
  });
});
