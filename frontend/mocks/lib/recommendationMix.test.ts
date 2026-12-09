import { describe, expect, it } from "vitest";
import { mixTasteAndExplore } from "./recommendationMix.ts";

const seq = (prefix: string, n: number) => Array.from({ length: n }, (_, i) => `${prefix}${i + 1}`);

describe("추천 섞기 mock (#602)", () => {
  it("취향 탐색 취향 탐색 취향 순서로 3 : 2를 반복한다", () => {
    expect(mixTasteAndExplore(seq("T", 6), seq("E", 4))).toEqual(["T1", "E1", "T2", "E2", "T3", "T4", "E3", "T5", "E4", "T6"]);
  });

  it("한쪽이 모자라면 다른 쪽으로 채우고, 줄기 안의 순서는 그대로다", () => {
    expect(mixTasteAndExplore(["T1"], seq("E", 4))).toEqual(["T1", "E1", "E2", "E3", "E4"]);
    expect(mixTasteAndExplore(seq("T", 3), ["E1"])).toEqual(["T1", "E1", "T2", "T3"]);
  });

  it("취향이 없으면 탐색만 그대로, 둘 다 없으면 빈 목록", () => {
    expect(mixTasteAndExplore([], seq("E", 3))).toEqual(["E1", "E2", "E3"]);
    expect(mixTasteAndExplore([], [])).toEqual([]);
  });
});
