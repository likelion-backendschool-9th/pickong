import { describe, expect, it } from "vitest";
import { applyOrder, isSameOrder, moveId } from "./placeOrder";

const items = (...ids: string[]) => ids.map((id) => ({ id }));
const ids = (list: { id: string }[]) => list.map((item) => item.id);

describe("applyOrder", () => {
  it("순서가 없으면 서버 순서 그대로", () => {
    const list = items("a", "b");
    expect(applyOrder(list, null)).toBe(list);
  });

  it("옮긴 순서대로 보여 준다", () => {
    expect(ids(applyOrder(items("a", "b", "c"), ["c", "a", "b"]))).toEqual(["c", "a", "b"]);
  });

  it("서버에서 빠진 장소는 빼고, 새로 담긴 장소는 서버 순서대로 뒤에 붙인다", () => {
    expect(ids(applyOrder(items("a", "b", "d", "e"), ["b", "c", "a"]))).toEqual(["b", "a", "d", "e"]);
  });
});

describe("isSameOrder", () => {
  it("순서가 없거나 서버 순서와 같으면 true", () => {
    expect(isSameOrder(items("a", "b"), null)).toBe(true);
    expect(isSameOrder(items("a", "b"), ["a", "b"])).toBe(true);
  });

  it("다르면 false", () => {
    expect(isSameOrder(items("a", "b"), ["b", "a"])).toBe(false);
  });

  it("빠진 장소만 다르면(나머지 순서가 같으면) true", () => {
    expect(isSameOrder(items("a", "b"), ["a", "x", "b"])).toBe(true);
  });
});

describe("moveId", () => {
  it("앞으로 · 뒤로 옮긴다", () => {
    expect(moveId(["a", "b", "c"], "c", "a")).toEqual(["c", "a", "b"]);
    expect(moveId(["a", "b", "c"], "a", "c")).toEqual(["b", "c", "a"]);
  });

  it("같은 자리 · 없는 id는 그대로", () => {
    const list = ["a", "b"];
    expect(moveId(list, "a", "a")).toBe(list);
    expect(moveId(list, "x", "a")).toBe(list);
  });
});
