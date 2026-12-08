import { describe, expect, it } from "vitest";
import { isSearchablePlaceQuery, isSingleInitialConsonant } from "./placeSearchQuery";

describe("isSingleInitialConsonant (#432)", () => {
  it("자음 한 글자는 쌍자음까지 해당하고, 앞뒤 공백은 뺀다", () => {
    for (const c of "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ") expect(isSingleInitialConsonant(c)).toBe(true);
    expect(isSingleInitialConsonant(" ㅂ ")).toBe(true);
  });

  it("겹자음 · 한 음절 · 모음 · 영문 · 숫자 · 두 글자 · 빈 값은 해당하지 않는다", () => {
    for (const c of "ㄳㄵㄶㄺㄻㄼㄽㄾㄿㅀㅄ") expect(isSingleInitialConsonant(c)).toBe(false);
    for (const q of ["성", "ㅏ", "a", "1", "ㅂㅅ", "북", ""]) expect(isSingleInitialConsonant(q)).toBe(false);
  });
});

describe("isSearchablePlaceQuery (#432)", () => {
  it("비었거나 자음 한 글자면 요청하지 않는다", () => {
    expect(isSearchablePlaceQuery("")).toBe(false);
    expect(isSearchablePlaceQuery("   ")).toBe(false);
    expect(isSearchablePlaceQuery("ㅂ")).toBe(false);
  });

  it("겹자음 · 한 음절 · 영문 한 글자 · 이어 친 자음은 요청한다", () => {
    for (const q of ["ㅄ", "성", "a", "ㅂㅊ", "북촌"]) expect(isSearchablePlaceQuery(q)).toBe(true);
  });
});
