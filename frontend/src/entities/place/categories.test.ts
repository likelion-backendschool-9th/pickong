import { describe, expect, it } from "vitest";
import { ALL_CATEGORIES, CATEGORY_PIN_ICON } from "./categories";

describe("CATEGORY_PIN_ICON", () => {
  it("모든 카테고리에 서로 다른 아이콘이 있다", () => {
    const icons = ALL_CATEGORIES.map((c) => CATEGORY_PIN_ICON[c]);
    expect(icons.every(Boolean)).toBe(true);
    expect(new Set(icons).size).toBe(ALL_CATEGORIES.length);
  });
});
