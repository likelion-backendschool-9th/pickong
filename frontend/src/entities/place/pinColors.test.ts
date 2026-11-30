import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import {
  DEFAULT_SAVED_PIN_COLORS,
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
