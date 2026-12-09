import { describe, expect, it } from "vitest";
import type { Place, SavedPlace } from "@/entities/place";
import { pickableSavedPlaces } from "./placePicker";

const saved = (id: string, name: string, region: string, collectionIds: string[] = []) =>
  ({ id: `s-${id}`, place: { id, name, region, address: "", category: "CAFE" } as unknown as Place, collectionIds }) as unknown as SavedPlace;

const ids = (places: Place[]) => places.map((p) => p.id);

describe("pickableSavedPlaces", () => {
  const list = [
    saved("a", "Salt Coffee", "성수동", ["c1"]),
    saved("b", "남소관", "강남", ["c1", "c2"]),
    saved("c", "성수 베이커리", "성수동"),
  ];

  it("전체면 저장 목록 순서대로 모두", () => {
    expect(ids(pickableSavedPlaces(list, "ALL", ""))).toEqual(["a", "b", "c"]);
  });

  it("컬렉션을 고르면 그 컬렉션에 든 장소만", () => {
    expect(ids(pickableSavedPlaces(list, "c1", ""))).toEqual(["a", "b"]);
    expect(ids(pickableSavedPlaces(list, "c2", ""))).toEqual(["b"]);
    expect(pickableSavedPlaces(list, "없는-컬렉션", "")).toEqual([]);
  });

  it("검색어로 거르고, 컬렉션과 함께 적용", () => {
    expect(ids(pickableSavedPlaces(list, "ALL", "성수"))).toEqual(["a", "c"]);
    expect(ids(pickableSavedPlaces(list, "c1", "성수"))).toEqual(["a"]);
  });

  it("exclude에 든 장소는 뺀다", () => {
    expect(ids(pickableSavedPlaces(list, "ALL", "", new Set(["b"])))).toEqual(["a", "c"]);
  });
});
