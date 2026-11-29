import { afterEach, expect, it, vi } from "vitest";
import { placeApi } from "./placeApi";

const bounds = { west: 126.9, south: 37.4, east: 127, north: 37.5 };
const backendPlace = {
  id: "41aea52c-6cd0-4e81-8fcc-9140aaa98576", sourceType: "SYSTEM", name: "실제 장소", address: null,
  lat: 37.5, lng: 127, category: null,
};

afterEach(() => vi.unstubAllGlobals());

it("실제 지도 응답의 UUID와 좌표를 유지하고 상세·회원 값을 만들지 않습니다", async () => {
  const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () =>
    Response.json({ places: [backendPlace], clusters: [{ lat: 37.5, lng: 127, count: 2, bounds }] }));
  vi.stubGlobal("fetch", fetchMock);
  const result = await placeApi.inBounds(bounds, "CAFE", undefined, true);
  expect(result.places[0]).toEqual({
    publicSummary: true, id: backendPlace.id, name: "실제 장소", sourceType: "SYSTEM", address: null,
    location: { lat: 37.5, lng: 127 }, category: null,
  });
  expect(result.clusters[0]).toMatchObject({ count: 2, location: { lat: 37.5, lng: 127 }, bounds });
  const [path, query] = String(fetchMock.mock.calls[0][0]).split("?");
  expect(path).toBe("/api/v1/places");
  expect(Object.fromEntries(new URLSearchParams(query))).toEqual({ bbox: "126.9,37.4,127,37.5", category: "CAFE", _map: "member" });
  await placeApi.listInBounds(bounds, null, undefined, true);
  expect(fetchMock.mock.calls[1][0]).toContain("cluster=false");
  await placeApi.inBounds(bounds, null);
  expect(fetchMock.mock.calls[2][0]).not.toContain("_map");
});

it("실제 상세에서 확인된 저장 상태와 시간 행을 보존합니다", async () => {
  const body = { ...backendPlace, visibility: "PUBLIC", imageUrl: "https://example.invalid/cover.png", saved: true,
    businessHours: [{ dayOfWeek: 1, openTime: 1200, closeTime: 1500, closed: false }],
    hoursExceptions: [{ exceptionDate: "2026-12-25", openTime: null, closeTime: null, closed: true, note: null }] };
  const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () => Response.json(body));
  vi.stubGlobal("fetch", fetchMock);
  const detail = await placeApi.publicDetail(body.id);
  expect(fetchMock.mock.calls[0][0]).toBe(`/api/v1/places/${body.id}?_map=member`);
  expect(detail).toMatchObject({ id: body.id, imageUrl: body.imageUrl, saved: true, businessHours: body.businessHours,
    hoursExceptions: body.hoursExceptions, location: { lat: body.lat, lng: body.lng } });
  expect(detail).not.toHaveProperty("visits");
});
