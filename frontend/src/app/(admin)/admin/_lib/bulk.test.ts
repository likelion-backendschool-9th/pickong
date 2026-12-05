import { describe, expect, it } from "vitest";
import { runBulk, visibleSelection } from "./bulk";

describe("일괄 처리", () => {
  it("중간에 실패해도 순서대로 끝까지 처리한다", async () => {
    const seen: number[] = [];
    const result = await runBulk([1, 2, 3], async (id) => {
      seen.push(id);
      if (id === 2) throw new Error("실패");
    });
    expect(seen).toEqual([1, 2, 3]);
    expect(result).toEqual({ done: 2, failed: [2] });
  });

  it("화면에 보이지 않는 선택은 빼고 화면 순서를 따른다", () => {
    expect(visibleSelection(new Set(["c", "a", "z"]), ["a", "b", "c"])).toEqual(["a", "c"]);
  });
});
