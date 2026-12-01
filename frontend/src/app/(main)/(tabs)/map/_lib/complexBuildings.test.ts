import { describe, expect, it } from "vitest";
import type { MapPlace } from "@/entities/place";
import { distanceMeters } from "@/shared/lib/geo";
import { buildingOf, groupComplexBuildings, SAME_BUILDING_METERS } from "./complexBuildings";

const place = (id: string, address: string | null, lat = 37.5, lng = 127): MapPlace =>
  ({ publicSummary: true, id, name: id, address, location: { lat, lng }, category: "CAFE", sourceType: "SYSTEM" }) as MapPlace;

/** 위도 차이로 약 m미터 북쪽 (1도 ≈ 111,195m) */
const north = (m: number) => 37.5 + m / 111_195;
const ids = (list: MapPlace[]) => list.map((p) => p.id).sort();

describe("groupComplexBuildings", () => {
  it("같은 주소에서 좌표가 같거나 10m 이내면 한 건물로 묶는다 (서울숲에이원: 7m 떨어진 두 좌표)", () => {
    const address = "서울특별시 성동구 상원12길 34";
    const list = [
      ...["a", "b", "c", "d"].map((id) => place(id, address, north(7))),
      ...["e", "f", "g", "h", "i", "j", "k"].map((id) => place(id, address)),
    ];
    const { singles, buildings } = groupComplexBuildings(list);
    expect(singles).toEqual([]);
    expect(buildings).toHaveLength(1);
    expect(buildings[0].places).toHaveLength(11);
    expect(buildings[0].address).toBe(address);
  });

  it("같은 주소라도 10m보다 멀면 다른 건물로 둔다 (단지형 주소)", () => {
    const { singles, buildings } = groupComplexBuildings([
      place("a", "올림픽로35길 104"),
      place("b", "올림픽로35길 104"),
      place("c", "올림픽로35길 104", north(SAME_BUILDING_METERS + 5)),
    ]);
    expect(buildings).toHaveLength(1);
    expect(ids(buildings[0].places)).toEqual(["a", "b"]);
    expect(ids(singles)).toEqual(["c"]);
  });

  it("10m 이내로 이어지면 끝과 끝이 10m보다 멀어도 한 건물이다", () => {
    const { buildings } = groupComplexBuildings([
      place("a", "주소"),
      place("b", "주소", north(8)),
      place("c", "주소", north(16)),
    ]);
    expect(buildings).toHaveLength(1);
    expect(ids(buildings[0].places)).toEqual(["a", "b", "c"]);
  });

  it("핀은 서로 다른 좌표들의 중심에 그린다 (한 좌표에 몰려도 쏠리지 않음)", () => {
    const { buildings } = groupComplexBuildings([
      place("a", "주소"),
      place("b", "주소"),
      place("c", "주소"),
      place("d", "주소", north(6)),
    ]);
    const center = buildings[0].location;
    expect(distanceMeters(center, { lat: 37.5, lng: 127 })).toBeCloseTo(3, 0);
  });

  it("좌표가 같아도 주소가 다르면 묶지 않는다", () => {
    const { buildings } = groupComplexBuildings([place("a", "소공로 36-13"), place("b", "소공로6길 13-7")]);
    expect(buildings).toEqual([]);
  });

  it("주소가 없는 장소는 묶지 않고, 앞뒤 공백은 무시한다", () => {
    const { singles, buildings } = groupComplexBuildings([place("a", null), place("b", null), place("c", " 문정로 96 "), place("d", "문정로 96")]);
    expect(ids(singles)).toEqual(["a", "b"]);
    expect(ids(buildings[0].places)).toEqual(["c", "d"]);
  });

  it("같은 장소들이면 순서가 달라도 같은 id이고, buildingOf로 장소의 건물을 찾는다", () => {
    const first = groupComplexBuildings([place("a", "문정로 96"), place("b", "문정로 96", north(3))]).buildings[0];
    const again = groupComplexBuildings([place("b", "문정로 96", north(3)), place("x", "다른 곳"), place("a", "문정로 96")]).buildings[0];
    expect(again.id).toBe(first.id);
    expect(buildingOf([first], "b")).toBe(first);
    expect(buildingOf([first], "z")).toBeNull();
  });
});
