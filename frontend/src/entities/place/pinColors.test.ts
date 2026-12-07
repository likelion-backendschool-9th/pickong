import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { CATEGORY_PIN_ICON } from "./categories";
import type { PlaceCategory } from "./model";
import {
  categoryPin,
  categoryPinIcon,
  savedPinIcon,
  DEFAULT_SAVED_PIN_COLORS,
  DEFAULT_SYSTEM_PIN_COLORS,
  normalizeSystemPinColors,
  SYSTEM_PIN_COLORS,
  SYSTEM_PIN_PALETTE,
  sameSystemPinColors,
  normalizeSavedPinColors,
  SAVED_PIN_COLORS,
  SAVED_PIN_PALETTE,
  sameSavedPinColors,
  savedPinSwatch,
} from "./pinColors";

describe("저장 핀 팔레트", () => {
  it("기본값은 지금까지의 모습(가고 싶은 곳 연두, 방문 완료 흰색)이다", () => {
    expect(DEFAULT_SAVED_PIN_COLORS).toEqual({ WANT_TO_GO: "LIME", VISITED: "WHITE" });
  });

  it("색마다 서로 다른 토큰이 있고, 모든 토큰이 globals.css에 있다", () => {
    const css = readFileSync(new URL("../../app/globals.css", import.meta.url), "utf8");
    const tokens = SAVED_PIN_COLORS.map((c) => SAVED_PIN_PALETTE[c].colorToken);
    expect(new Set(tokens).size).toBe(SAVED_PIN_COLORS.length);
    for (const c of SAVED_PIN_COLORS) {
      expect(css).toContain(`${SAVED_PIN_PALETTE[c].colorToken}:`);
      expect(css).toContain(`${SAVED_PIN_PALETTE[c].textColorToken}:`);
    }
  });
});

describe("normalizeSavedPinColors", () => {
  it("팔레트에 있는 값은 그대로 둔다", () => {
    expect(normalizeSavedPinColors({ WANT_TO_GO: "ROSE", VISITED: "INK" })).toEqual({ WANT_TO_GO: "ROSE", VISITED: "INK" });
  });

  it("없거나 모르는 값은 그 상태의 기본 색으로 바꾼다", () => {
    expect(normalizeSavedPinColors({ WANT_TO_GO: "PURPLE", VISITED: 3 })).toEqual(DEFAULT_SAVED_PIN_COLORS);
    expect(normalizeSavedPinColors(null)).toEqual(DEFAULT_SAVED_PIN_COLORS);
    expect(normalizeSavedPinColors({ VISITED: "NAVY" })).toEqual({ WANT_TO_GO: "LIME", VISITED: "NAVY" });
  });

  it("Object.prototype의 이름은 색으로 보지 않는다", () => {
    expect(normalizeSavedPinColors({ WANT_TO_GO: "toString" })).toEqual(DEFAULT_SAVED_PIN_COLORS);
  });
});

describe("savedPinSwatch", () => {
  it("방문 상태에 맞는 색의 토큰을 준다", () => {
    const colors = { WANT_TO_GO: "VIOLET", VISITED: "AMBER" } as const;
    expect(savedPinSwatch(colors, "WANT_TO_GO").colorToken).toBe("--color-saved-pin-violet");
    expect(savedPinSwatch(colors, "VISITED").colorToken).toBe("--color-saved-pin-amber");
  });

  it("진한 핀은 흰 글자, 밝은 핀은 진한 글자다", () => {
    expect(SAVED_PIN_PALETTE.NAVY.textColorToken).toBe("--color-saved-pin-text-light");
    expect(SAVED_PIN_PALETTE.WHITE.textColorToken).toBe("--color-saved-pin-text-dark");
  });
});

it("sameSavedPinColors는 두 상태가 모두 같을 때만 같다", () => {
  expect(sameSavedPinColors(DEFAULT_SAVED_PIN_COLORS, { WANT_TO_GO: "LIME", VISITED: "WHITE" })).toBe(true);
  expect(sameSavedPinColors(DEFAULT_SAVED_PIN_COLORS, { WANT_TO_GO: "LIME", VISITED: "INK" })).toBe(false);
});

describe("시스템 핀 팔레트", () => {
  const css = readFileSync(new URL("../../app/globals.css", import.meta.url), "utf8");

  it("색마다 서로 다른 토큰이 있고, 모든 토큰이 globals.css에 있다", () => {
    const tokens = SYSTEM_PIN_COLORS.map((c) => SYSTEM_PIN_PALETTE[c].colorToken);
    expect(new Set(tokens).size).toBe(SYSTEM_PIN_COLORS.length);
    for (const token of tokens) expect(css).toContain(`${token}:`);
  });

  it("기본값은 카테고리마다 서로 다른 색이다 (place_category_mapping.md 10.2)", () => {
    const colors = Object.values(DEFAULT_SYSTEM_PIN_COLORS);
    expect(new Set(colors).size).toBe(colors.length);
    expect(DEFAULT_SYSTEM_PIN_COLORS.RESTAURANT).toBe("ORANGE");
    expect(DEFAULT_SYSTEM_PIN_COLORS.ETC).toBe("GRAY");
  });
});

describe("normalizeSystemPinColors", () => {
  it("모든 카테고리를 채우고, 없거나 모르는 값은 그 카테고리의 기본 색으로 바꾼다", () => {
    const result = normalizeSystemPinColors({ CAFE: "TEAL", SHOP: "NEON", toString: "GRAY" });
    expect(result).toEqual({ ...DEFAULT_SYSTEM_PIN_COLORS, CAFE: "TEAL" });
    expect(normalizeSystemPinColors(undefined)).toEqual(DEFAULT_SYSTEM_PIN_COLORS);
  });

  it("두 카테고리가 같은 색이어도 그대로 둔다 (회원이 고른 값)", () => {
    expect(normalizeSystemPinColors({ CAFE: "ORANGE" }).CAFE).toBe("ORANGE");
  });
});

describe("categoryPinIcon", () => {
  it("카테고리 아이콘을 주고, 모르는 카테고리와 null은 기타 아이콘", () => {
    expect(categoryPinIcon("RESTAURANT")).toBe(CATEGORY_PIN_ICON.RESTAURANT);
    expect(categoryPinIcon("UNKNOWN")).toBe(CATEGORY_PIN_ICON.ETC);
    expect(categoryPinIcon("toString")).toBe(CATEGORY_PIN_ICON.ETC);
    expect(categoryPinIcon(null)).toBe(CATEGORY_PIN_ICON.ETC);
  });
});

describe("savedPinIcon", () => {
  it("찜콩 핀은 카테고리 아이콘을 쓰고, 기타 · 모르는 카테고리 · null은 아이콘이 없다", () => {
    expect(savedPinIcon("CAFE")).toBe(CATEGORY_PIN_ICON.CAFE);
    expect(savedPinIcon("ETC")).toBeUndefined();
    expect(savedPinIcon("UNKNOWN")).toBeUndefined();
    expect(savedPinIcon(null)).toBeUndefined();
  });
});

describe("categoryPin", () => {
  it("회원이 고른 색과 카테고리 아이콘을 준다", () => {
    const pin = categoryPin("CAFE", { ...DEFAULT_SYSTEM_PIN_COLORS, CAFE: "INDIGO" });
    expect(pin.colorToken).toBe("--color-pin-indigo");
    expect(pin.icon).toBe(CATEGORY_PIN_ICON.CAFE);
  });

  it("색을 넘기지 않으면 기본 색, 모르는 카테고리는 기타 색과 아이콘", () => {
    expect(categoryPin("RESTAURANT").colorToken).toBe("--color-pin-orange");
    const unknown = categoryPin("UNKNOWN" as PlaceCategory);
    expect(unknown.colorToken).toBe("--color-pin-gray");
    expect(unknown.icon).toBe(CATEGORY_PIN_ICON.ETC);
    // 실제 지도 응답은 카테고리가 null일 수 있습니다.
    expect(categoryPin(null)).toEqual(categoryPin("ETC"));
  });
});

it("sameSystemPinColors는 모든 카테고리가 같을 때만 같다", () => {
  expect(sameSystemPinColors(DEFAULT_SYSTEM_PIN_COLORS, { ...DEFAULT_SYSTEM_PIN_COLORS })).toBe(true);
  expect(sameSystemPinColors(DEFAULT_SYSTEM_PIN_COLORS, { ...DEFAULT_SYSTEM_PIN_COLORS, PARK: "TEAL" })).toBe(false);
});

