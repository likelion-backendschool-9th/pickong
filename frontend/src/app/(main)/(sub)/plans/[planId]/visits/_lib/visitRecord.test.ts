import { describe, expect, it } from "vitest";
import type { Place } from "@/entities/place";
import type { PlanItem } from "@/entities/plan";
import { remainingCount, unsavedExtras, visitRecordInput } from "./visitRecord";

const place = (id: string) => ({ id, name: id }) as unknown as Place;
const item = (id: string): PlanItem => ({ id, place: place(`p-${id}`), fixedTime: null, visited: false });

describe("방문 기록", () => {
  const items = [item("1"), item("2"), item("3")];

  it("뺀 곳은 체크했더라도 다녀온 곳으로 보내지 않는다", () => {
    expect(visitRecordInput(items, { visited: ["1", "2"], removed: ["2"], extras: [place("x")] })).toEqual({
      visitedItemIds: ["1"],
      removedItemIds: ["2"],
      extraPlaceIds: ["x"],
    });
  });

  it("일정에 없는 항목 id는 보내지 않는다", () => {
    expect(visitRecordInput(items, { visited: ["9"], removed: ["8"], extras: [] })).toEqual({
      visitedItemIds: [],
      removedItemIds: [],
      extraPlaceIds: [],
    });
  });

  it("남는 장소 수 = 빼지 않은 곳 + 추가한 곳", () => {
    expect(remainingCount(items, { visited: [], removed: ["1", "2", "3"], extras: [] })).toBe(0);
    expect(remainingCount(items, { visited: [], removed: ["1", "2", "3"], extras: [place("x")] })).toBe(1);
    expect(remainingCount(items, { visited: [], removed: [], extras: [] })).toBe(3);
  });

  it("내 지도에 없는 추가 장소만 골라 낸다", () => {
    expect(unsavedExtras([place("a"), place("b")], new Set(["a"])).map((p) => p.id)).toEqual(["b"]);
  });
});
