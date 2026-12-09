import { describe, expect, it } from "vitest";
import { mergeVisibleOrder } from "./visibleOrder";

describe("mergeVisibleOrder", () => {
  it("필터가 없으면(모두 보이면) 바꾼 순서 그대로", () => {
    expect(mergeVisibleOrder(["a", "b", "c"], ["c", "a", "b"])).toEqual(["c", "a", "b"]);
  });

  it("숨겨진 컬렉션은 제자리에 두고, 보이는 자리에만 새 순서로 채운다", () => {
    expect(mergeVisibleOrder(["A", "b", "C", "d", "E"], ["E", "A", "C"])).toEqual(["E", "b", "A", "d", "C"]);
  });

  it("보이는 컬렉션이 하나면 전체 순서가 그대로", () => {
    expect(mergeVisibleOrder(["a", "B", "c"], ["B"])).toEqual(["a", "B", "c"]);
  });

  it("전체 목록에 없는 id는 버린다", () => {
    expect(mergeVisibleOrder(["a", "B", "C"], ["C", "gone", "B"])).toEqual(["a", "C", "B"]);
  });
});
