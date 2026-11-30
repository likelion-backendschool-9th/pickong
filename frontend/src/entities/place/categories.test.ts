import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { ALL_CATEGORIES, CATEGORY_PIN, categoryPin } from "./categories";
import type { PlaceCategory } from "./model";

describe("categoryPin", () => {
  it("모든 카테고리에 서로 다른 색과 아이콘이 있다", () => {
    const pins = ALL_CATEGORIES.map((c) => CATEGORY_PIN[c]);
    expect(new Set(pins.map((p) => p.colorToken)).size).toBe(ALL_CATEGORIES.length);
    expect(new Set(pins.map((p) => p.icon)).size).toBe(ALL_CATEGORIES.length);
  });

  it("모르는 카테고리는 기타(ETC)와 같다", () => {
    expect(categoryPin("UNKNOWN" as PlaceCategory)).toBe(CATEGORY_PIN.ETC);
  });

  it("색 토큰마다 globals.css에 값이 있다", () => {
    const css = readFileSync(new URL("../../app/globals.css", import.meta.url), "utf8");
    for (const { colorToken } of Object.values(CATEGORY_PIN)) {
      expect(css).toContain(`${colorToken}:`);
    }
  });
});
