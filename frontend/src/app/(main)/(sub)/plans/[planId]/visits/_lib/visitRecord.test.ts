import { describe, expect, it } from "vitest";
import type { Place } from "@/entities/place";
import type { PlanItem } from "@/entities/plan";
import { moveRow, rowOfExtra, rowOfItem, setAllVisited, toggleRow, unsavedExtras, visitRecordInput } from "./visitRecord";

const place = (id: string) => ({ id, name: id }) as unknown as Place;
const item = (id: string, visited = false): PlanItem => ({ id, place: place(`p-${id}`), fixedTime: null, visited });

describe("방문 기록", () => {
  const rows = [rowOfItem(item("1")), rowOfItem(item("2", true)), rowOfExtra(place("x"))];

  it("요청 본문은 줄 순서 그대로, 새로 추가한 곳은 id 없이 다녀온 곳", () => {
    expect(visitRecordInput(moveRow(rows, 2, 0))).toEqual({
      items: [
        { id: null, placeId: "x", visited: true },
        { id: "1", placeId: "p-1", visited: false },
        { id: "2", placeId: "p-2", visited: true },
      ],
    });
  });

  it("순서 옮기기: 범위를 벗어나거나 같은 자리면 그대로", () => {
    expect(moveRow(rows, 0, 1).map((r) => r.key)).toEqual(["2", "1", "extra-x"]);
    expect(moveRow(rows, 0, 5)).toBe(rows);
    expect(moveRow(rows, 1, 1)).toBe(rows);
  });

  it("체크 · 전체 선택은 일정에 있던 곳만 바꾸고, 새로 추가한 곳은 언제나 다녀온 곳", () => {
    expect(toggleRow(rows, "1")[0].visited).toBe(true);
    expect(toggleRow(rows, "extra-x")[2].visited).toBe(true);
    expect(setAllVisited(rows, false).map((r) => r.visited)).toEqual([false, false, true]);
  });

  it("내 지도에 없는 추가 장소만 골라 낸다", () => {
    const withSaved = [...rows, rowOfExtra(place("y"))];
    expect(unsavedExtras(withSaved, new Set(["y"])).map((p) => p.id)).toEqual(["x"]);
  });
});
