import { describe, expect, it } from "vitest";
import type { MapPlace } from "@/entities/place";
import { buildingBadge, COMPLEX_BUILDING_PIN, findBuilding, markerToHighlight, toBuildingMarker } from "./buildingMarker";
import type { ComplexBuilding } from "./complexBuildings";

const building = (id: string, count: number): ComplexBuilding => ({
  id,
  address: "성동구 상원12길 34",
  location: { lat: 37.5, lng: 127 },
  places: Array.from({ length: count }, (_, i) => ({ id: `${id}-${i}` }) as MapPlace),
});

describe("buildingMarker", () => {
  it("장소 수를 배지로, 세 자리부터는 99+", () => {
    expect(buildingBadge(2)).toBe("2");
    expect(buildingBadge(99)).toBe("99");
    expect(buildingBadge(100)).toBe("99+");
  });

  it("복합 건물을 사각형 건물 핀 마커로 바꾼다", () => {
    const marker = toBuildingMarker(building("b1", 11));
    expect(marker).toMatchObject({ position: { lat: 37.5, lng: 127 }, title: "성동구 상원12길 34", label: "11", tone: "place" });
    expect(marker.appearance).toBe(COMPLEX_BUILDING_PIN);
    expect(COMPLEX_BUILDING_PIN.shape).toBe("square");
  });

  it("누른 마커가 건물 마커일 때만 그 건물을 찾는다", () => {
    const list = [building("b1", 2), building("b2", 3)];
    expect(findBuilding(list, toBuildingMarker(list[1]).id)).toBe(list[1]);
    expect(findBuilding(list, "poi:b2")).toBeNull();
    expect(findBuilding(list, "building:없음")).toBeNull();
  });

  it("고른 장소가 건물 안이면 건물 마커를, 아니면 고른 마커를 강조한다", () => {
    const b = building("b1", 2);
    expect(markerToHighlight("poi:b1-0", b)).toBe(toBuildingMarker(b).id);
    expect(markerToHighlight("poi:x", null)).toBe("poi:x");
    expect(markerToHighlight(null, null)).toBeNull();
  });
});
