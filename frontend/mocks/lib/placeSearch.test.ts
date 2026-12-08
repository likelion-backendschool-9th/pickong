import { describe, expect, it } from "vitest";
import { isSingleInitialConsonant, matchRank, PLACE_SEARCH_LIMIT, searchPlaces } from "./placeSearch.ts";

const place = (name: string, region = "성수동", address = "서울특별시 성동구") => ({ name, region, address });

describe("matchRank", () => {
  it("이름 일치 > 이름 시작 > 이름 포함 > 동네 > 주소 순", () => {
    expect(matchRank(place("카페"), "카페")).toBe(0);
    expect(matchRank(place("카페 온유"), "카페")).toBe(1);
    expect(matchRank(place("성수 카페"), "카페")).toBe(2);
    expect(matchRank(place("온유"), "성수")).toBe(3);
    expect(matchRank(place("온유", "서교동", "서울특별시 성동구"), "성동")).toBe(4);
  });

  it("공백과 대소문자를 무시하고, 일치하지 않으면 null", () => {
    expect(matchRank(place("Cafe Onyu"), "cafeon")).toBe(1);
    expect(matchRank(place("온유"), "명동")).toBeNull();
    expect(matchRank(place("온유"), "  ")).toBeNull();
  });
});

describe("searchPlaces", () => {
  it("가까운 순서로 limit곳까지, 순위가 같으면 원래 순서를 유지함", () => {
    const places = [place("성수 카페"), place("카페 B"), place("카페"), place("카페 A"), place("빵집")];
    expect(searchPlaces(places, "카페", 3).map((p) => p.name)).toEqual(["카페", "카페 B", "카페 A"]);
  });
});

describe("지도 중심이 있으면 가까운 곳 먼저 (#521, 백엔드와 같은 규칙)", () => {
  const at = (name: string, meters: number, region = "성수동") => ({ ...place(name, region), meters });
  const byMeters = (p: { meters: number }) => p.meters;

  it("1km 안의 포함 일치가 멀리 있는 완전 · 앞부분 일치보다 먼저, 같은 묶음에서는 일치 단계 → 거리 순", () => {
    const places = [at("국밥", 13_000), at("국밥대전점", 141_000), at("육전국밥", 300), at("국밥특공대", 800), at("순대국밥", 100)];
    expect(searchPlaces(places, "국밥", 20, byMeters).map((p) => p.name))
      .toEqual(["국밥특공대", "순대국밥", "육전국밥", "국밥", "국밥대전점"]);
  });

  it("동네 · 주소로만 찾은 곳은 가까워도 이름으로 찾은 곳 뒤", () => {
    const places = [at("온유", 0, "국밥동"), at("국밥집", 50_000)];
    expect(searchPlaces(places, "국밥", 20, byMeters).map((p) => p.name)).toEqual(["국밥집", "온유"]);
  });

  it("거리를 주지 않으면 지금처럼 일치 단계 순", () => {
    const places = [at("육전국밥", 0), at("국밥", 13_000)];
    expect(searchPlaces(places, "국밥", 20).map((p) => p.name)).toEqual(["국밥", "육전국밥"]);
  });
});

describe("장소 검색 개수 · 자음 한 글자 (#432, 백엔드와 같은 규칙)", () => {
  it("최대 20곳 (#521)", () => {
    const many = Array.from({ length: 25 }, (_, i) => place(`카페${i}`));
    expect(PLACE_SEARCH_LIMIT).toBe(20);
    expect(searchPlaces(many, "카페", PLACE_SEARCH_LIMIT)).toHaveLength(20);
  });

  it("자음 한 글자(쌍자음 포함)만 해당하고, 겹자음 · 음절 · 영문 · 숫자 · 두 글자는 아님", () => {
    for (const c of "ㄱㄲㅂㅆㅎ") expect(isSingleInitialConsonant(c)).toBe(true);
    expect(isSingleInitialConsonant(" ㅂ ")).toBe(true);
    for (const q of ["ㅄ", "ㄳ", "성", "ㅏ", "a", "1", "ㅂㅅ", ""]) expect(isSingleInitialConsonant(q)).toBe(false);
  });
});
