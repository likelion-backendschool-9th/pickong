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
  const result = await placeApi.inBounds(bounds, { category: "CAFE" });
  expect(result.places[0]).toEqual({
    publicSummary: true, id: backendPlace.id, name: "실제 장소", sourceType: "SYSTEM", address: null,
    location: { lat: 37.5, lng: 127 }, category: null,
  });
  expect(result.clusters[0]).toMatchObject({ count: 2, location: { lat: 37.5, lng: 127 }, bounds });
  const [path, query] = String(fetchMock.mock.calls[0][0]).split("?");
  expect(path).toBe("/api/v1/places");
  expect(Object.fromEntries(new URLSearchParams(query))).toEqual({ bbox: "126.9,37.4,127,37.5", category: "CAFE" });
  await placeApi.listInBounds(bounds, { category: null });
  expect(fetchMock.mock.calls[1][0]).toContain("cluster=false");
  await placeApi.inBounds(bounds, { category: null });
  expect(fetchMock.mock.calls[2][0]).not.toContain("_map");
});

it("중첩 상세 계약에서 UUID, 저장 레코드와 영업시간을 그대로 받습니다", async () => {
  const place = { ...backendPlace, visibility: "PUBLIC", isCustom: false, imageUrl: "https://example.invalid/cover.png" };
  const body = { place, saved: null,
    weeklyHours: [{ dayOfWeek: 1, openTime: 1200, closeTime: 1500, closed: false }],
    hoursExceptions: [{ exceptionDate: "2026-12-25", openTime: null, closeTime: null, closed: true, note: null }] };
  const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () => Response.json(body));
  vi.stubGlobal("fetch", fetchMock);
  const detail = await placeApi.detail(place.id);
  expect(fetchMock.mock.calls[0][0]).toBe("/api/v1/places/" + place.id);
  expect(detail).toMatchObject({ place: { id: place.id, imageUrl: place.imageUrl, location: { lat: place.lat, lng: place.lng } },
    saved: null, weeklyHours: body.weeklyHours, hoursExceptions: body.hoursExceptions, visits: null });
});
