import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { authRoutes } from "./auth.ts";
import { collectionVersionRoutes } from "./collectionVersions.ts";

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

/** 판매 버전 mock (#290 · #291)이 백엔드와 같은 계약 · 오류 코드인지 확인합니다 (common 5.22). */
describe("판매 버전 mock", () => {
  let server: Server;
  let base: string;
  let owner: string;
  let other: string;

  beforeAll(async () => {
    const router = createRouter([...collectionVersionRoutes, ...authRoutes]);
    server = createServer((req, res) => router(req, res));
    await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
    owner = await signIn(base, "seoyeon");
    other = await signIn(base, "jimin");
  });

  afterAll(async () => {
    await new Promise<void>((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())));
  });

  const get = async (path: string, session?: string) => {
    const response = await fetch(`${base}/api/v1${path}`, { headers: session ? { cookie: session } : {} });
    return { status: response.status, json: await response.json() };
  };

  it("목록: 최신 번호부터, 장소 없이 장소 수만", async () => {
    const { status, json } = await get("/collections/c-photo/versions", owner);

    expect(status).toBe(200);
    expect(json.map((v: { versionNo: number }) => v.versionNo)).toEqual([2, 1]);
    expect(json[0]).toEqual({
      versionNo: 2,
      title: "서울 사진 명소",
      description: "사진 찍기 좋은 골목과 공원.",
      placeCount: 4,
      createdAt: expect.any(String),
    });
  });

  it("목록: 판매된 적 없으면 빈 배열", async () => {
    expect(await get("/collections/c-cafe/versions", owner)).toEqual({ status: 200, json: [] });
  });

  it("상세: 핀과 순서대로 장소(position · 좌표 · 전화 · 사진 · 영업시간)", async () => {
    const { status, json } = await get("/collections/c-photo/versions/1", owner);

    expect(status).toBe(200);
    expect(json).toMatchObject({ versionNo: 1, pinColor: "GREEN", pinIcon: null, placeCount: 3 });
    expect(json.places.map((p: { position: number }) => p.position)).toEqual([0, 1, 2]);
    expect(json.places[1]).toMatchObject({
      placeId: "p-onyu",
      phone: "02-000-0000",
      imageUrl: "/images/photos/cafe.jpg",
      businessHours: [
        { dayOfWeek: 0, openTime: 0, closeTime: 0, closed: true },
        { dayOfWeek: 1, openTime: 600, closeTime: 1320, closed: false },
        { dayOfWeek: 5, openTime: 660, closeTime: 1500, closed: false },
      ],
    });
    // 판매 뒤에 올라온 사진은 구매 당시 버전에 없음
    expect(json.places[2]).toMatchObject({ placeId: "p-momo", imageUrl: null });
  });

  it.each(["3", "0", "01", "+1", "abc"])("상세: 없는 번호 · 형식이 틀린 번호 %s는 404", async (versionNo) => {
    const { status, json } = await get(`/collections/c-photo/versions/${versionNo}`, owner);

    expect(status).toBe(404);
    expect(json.code).toBe("COLLECTION_VERSION_NOT_FOUND");
  });

  it("남의 컬렉션: 볼 수 있으면 403, 볼 수 없으면 404, 비로그인 401", async () => {
    expect((await get("/collections/c-photo/versions", other)).json.code).toBe("COLLECTION_VERSIONS_OWNER_ONLY");
    expect((await get("/collections/c-photo/versions/1", other)).status).toBe(403);
    expect((await get("/collections/c-cafe/versions", other)).json.code).toBe("COLLECTION_NOT_FOUND");
    expect((await get("/collections/c-photo/versions")).status).toBe(401);
  });
});
