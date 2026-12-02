import { describe, expect, it } from "vitest";
import type { SavedPlaceDto } from "./dto";
import { toPlaceCluster, toPlaceDetail, toSavedPlace } from "./mapper";

describe("toPlaceCluster", () => {
  const dto = { lat: 37.5, lng: 127, count: 3, bounds: { west: 126.9, south: 37.4, east: 127.1, north: 37.6 } };

  it("좌표 · 개수 · 범위를 옮긴다", () => {
    expect(toPlaceCluster(dto)).toMatchObject({
      location: { lat: 37.5, lng: 127 },
      count: 3,
      bounds: { west: 126.9, south: 37.4, east: 127.1, north: 37.6 },
    });
  });

  it("범위가 같으면 id가 같고, 다르면 다르다", () => {
    expect(toPlaceCluster(dto).id).toBe(toPlaceCluster({ ...dto, count: 9 }).id);
    expect(toPlaceCluster(dto).id).not.toBe(toPlaceCluster({ ...dto, bounds: { ...dto.bounds, west: 126 } }).id);
  });
});

describe("toSavedPlace · 내 사진 (#292)", () => {
  const dto: SavedPlaceDto = {
    id: "12",
    place: {
      id: "p-1", name: "장소", address: "주소", region: "성수", lat: 37.5, lng: 127, category: "CAFE",
      isCustom: false, visibility: "PUBLIC", description: "", imageUrl: "https://default.jpg", businessHours: null,
    },
    collectionIds: [],
    visitStatus: "WANT_TO_GO",
    memo: null,
    savedAt: "2026-12-01T00:00:00Z",
    source: { type: "SEARCH", refId: null, label: "직접 저장" },
    photo: { id: "45", url: "https://signed/mine.webp", createdAt: "2026-12-01T01:00:00Z" },
  };

  it("내 사진을 옮기고, 장소 기본 사진은 그대로 둔다", () => {
    const saved = toSavedPlace(dto);
    expect(saved.photo).toEqual({ id: "45", url: "https://signed/mine.webp", createdAt: "2026-12-01T01:00:00Z" });
    expect(saved.place.imageUrl).toBe("https://default.jpg");
  });

  it("사진이 null이거나 빠진 응답(예전 서버)은 photo=null", () => {
    expect(toSavedPlace({ ...dto, photo: null }).photo).toBeNull();
    const withoutPhoto: SavedPlaceDto = { ...dto };
    delete withoutPhoto.photo;
    expect(toSavedPlace(withoutPhoto).photo).toBeNull();
  });

  it("장소 상세의 saved에도 내 사진이 들어간다", () => {
    const detail = toPlaceDetail({
      place: { ...dto.place },
      weeklyHours: [],
      hoursExceptions: [],
      saved: dto,
    });
    expect(detail.saved?.photo?.url).toBe("https://signed/mine.webp");
  });
});
