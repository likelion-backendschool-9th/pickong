import { describe, expect, it } from "vitest";
import { toVersion, toVersionDetail } from "./mapper";

describe("판매 버전 mapper", () => {
  it("빈 설명은 null", () => {
    expect(toVersion({ versionNo: 1, title: "판매", description: "", placeCount: 3, createdAt: "2026-12-07T00:00:00Z" }))
      .toEqual({ versionNo: 1, title: "판매", description: null, placeCount: 3, createdAt: "2026-12-07T00:00:00Z" });
  });

  it("장소는 position 순, 영업시간은 요일 순, 빠진 값은 null · 빈 배열", () => {
    const detail = toVersionDetail({
      versionNo: 2,
      title: "판매",
      placeCount: 2,
      createdAt: "2026-12-07T00:00:00Z",
      pinColor: "GREEN",
      pinIcon: "",
      places: [
        {
          position: 1, placeId: "b", name: "둘째", lat: 37.5, lng: 127, category: "CAFE", imageUrl: "",
          businessHours: [
            { dayOfWeek: 3, openTime: 600, closeTime: 1200, closed: false },
            { dayOfWeek: 0, openTime: 0, closeTime: 0, closed: true },
          ],
        },
        { position: 0, placeId: "a", name: "첫째", address: "주소", lat: 37.6, lng: 127.1, category: "PARK", phone: "02", imageUrl: "https://cdn.example/park.jpg", businessHours: null },
      ],
    });

    expect(detail.pinIcon).toBeNull();
    expect(detail.places.map((p) => p.name)).toEqual(["첫째", "둘째"]);
    expect(detail.places[0]).toMatchObject({ address: "주소", phone: "02", description: null, imageUrl: "https://cdn.example/park.jpg", businessHours: [] });
    expect(detail.places[1]).toMatchObject({ address: null, phone: null, imageUrl: null });
    expect(detail.places[1].businessHours.map((h) => h.dayOfWeek)).toEqual([0, 3]);
  });
});
