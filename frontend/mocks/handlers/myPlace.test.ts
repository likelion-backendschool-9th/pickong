import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createRouter } from "../router.ts";
import { placeRoutes } from "./places.ts";

/** 내 장소 만들기 mock (#312)이 백엔드 POST /places와 같은 계약 · 오류 코드인지 확인합니다. */
describe("내 장소 만들기 mock", () => {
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

  const valid = { name: "노을 벤치", lat: 37.5446, lng: 127.0525, category: "CAFE", description: "산책길 끝" };

  it("201: 비공개 내 장소를 만들고 내 지도에 저장한다 (응답 PlaceDto + savedPlaceId)", async () => {
    const created = await call("POST", "/api/v1/places", valid);

    expect(created.status).toBe(201);
    expect(created.json).toMatchObject({ name: "노을 벤치", category: "CAFE", isCustom: true, visibility: "PRIVATE", imageUrl: null });
    expect(created.json.savedPlaceId).toEqual(expect.any(String));
    const saved = (await call("GET", "/api/v1/saved-places")).json.find((s: { id: string }) => s.id === created.json.savedPlaceId);
    expect(saved).toMatchObject({ place: { id: created.json.id }, source: { type: "CUSTOM" }, photo: null });
  });

  it("공개 범위 · 사진 주소를 보내도 비공개 · 사진 없음", async () => {
    const created = await call("POST", "/api/v1/places", { ...valid, visibility: "PUBLIC", imageUrl: "blob:http://x/1" });

    expect(created.json).toMatchObject({ visibility: "PRIVATE", imageUrl: null });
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
});
