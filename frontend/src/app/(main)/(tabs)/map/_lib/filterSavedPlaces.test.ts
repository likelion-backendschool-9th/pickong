import { describe, expect, it } from "vitest";
import type { SavedPlace } from "@/entities/place";
import { EMPTY_FILTER, filterSavedPlaces, isCollectionSelected } from "./filterSavedPlaces";

const sp = (id: string, category: string, collectionIds: string[], visitStatus = "WANT_TO_GO"): SavedPlace =>
  ({
    id,
    place: { id, name: id === "a" ? "카페 온유" : "소품샵 모모", region: "성수동", address: "", category },
    collectionIds,
    visitStatus,
  }) as unknown as SavedPlace;

const list = [sp("a", "CAFE", ["c1"]), sp("b", "SHOP", [], "VISITED")];

describe("filterSavedPlaces", () => {
  it("조건이 없으면 전부", () => expect(filterSavedPlaces(list, EMPTY_FILTER)).toHaveLength(2));
  it("검색어는 띄어쓰기를 무시한다", () =>
    expect(filterSavedPlaces(list, { ...EMPTY_FILTER, query: "카페온" }).map((s) => s.id)).toEqual(["a"]));
  it("컬렉션 없음 · 카테고리 · 방문 상태로 거른다", () => {
    expect(filterSavedPlaces(list, { ...EMPTY_FILTER, collectionId: "NONE" }).map((s) => s.id)).toEqual(["b"]);
    expect(filterSavedPlaces(list, { ...EMPTY_FILTER, category: "SHOP" }).map((s) => s.id)).toEqual(["b"]);
    expect(filterSavedPlaces(list, { ...EMPTY_FILTER, visit: "VISITED" }).map((s) => s.id)).toEqual(["b"]);
  });

  describe("컬렉션을 고르면 (#571)", () => {
    // 실제 응답처럼 collectionIds가 비어 있어도 담긴 장소 id로 거른다
    const empty = [sp("a", "CAFE", []), sp("b", "SHOP", [], "VISITED")];
    const c1 = { ...EMPTY_FILTER, collectionId: "c1" };

    it("저장 장소의 collectionIds가 아니라 컬렉션에 담긴 장소 id로 거른다", () =>
      expect(filterSavedPlaces(empty, c1, new Set(["b"])).map((s) => s.id)).toEqual(["b"]));
    it("담긴 장소를 아직 받지 못했으면 비어 있다", () => expect(filterSavedPlaces(empty, c1)).toEqual([]));
    it("빈 컬렉션이면 비어 있다", () => expect(filterSavedPlaces(empty, c1, new Set())).toEqual([]));
  });
});

describe("isCollectionSelected", () => {
  it("전체 · 컬렉션 없음이 아니면 컬렉션 하나를 고른 것", () => {
    expect(isCollectionSelected("ALL")).toBe(false);
    expect(isCollectionSelected("NONE")).toBe(false);
    expect(isCollectionSelected("c1")).toBe(true);
  });
});
