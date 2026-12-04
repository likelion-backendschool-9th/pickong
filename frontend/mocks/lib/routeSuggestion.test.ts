import { describe, expect, it } from "vitest";
import { estimateMinutes, routeLegs, suggestRoute, type RouteStop } from "./routeSuggestion.ts";

/** 위도 37.5 한 줄 위의 장소. 백엔드 PlanRouteIntegrationTest와 같은 좌표입니다. */
const stop = (id: string, lng: number, fixedTime: string | null = null): RouteStop => ({ id, lat: 37.5, lng, fixedTime });

describe("동선 추천 mock", () => {
  it("이동 시간은 백엔드 · 화면과 같은 어림값", () => {
    expect(estimateMinutes(stop("a", 127.0), stop("b", 127.0))).toBe(3);
    expect(estimateMinutes(stop("a", 127.0), stop("b", 127.01))).toBe(15);
    expect(estimateMinutes(stop("a", 127.0), stop("b", 127.03))).toBe(22);
  });

  it("1번에서 출발해 가장 짧은 순서: A → C → D → B, 56분 → 45분", () => {
    const result = suggestRoute([stop("A", 127.0), stop("B", 127.03), stop("C", 127.01), stop("D", 127.02)]);
    expect(result).toEqual({ itemIds: ["A", "C", "D", "B"], currentMinutes: 56, suggestedMinutes: 45, improved: true, estimated: true, walkingLimited: false });
  });

  it("고정 시간이 있는 장소끼리는 시간 순서를 지킨다", () => {
    const result = suggestRoute([stop("A", 127.0), stop("D", 127.02, "12:00"), stop("C", 127.01), stop("B", 127.03, "11:00")]);
    expect(result.itemIds).toEqual(["A", "C", "B", "D"]);
    expect(result.suggestedMinutes).toBe(49);
  });

  it("지금 순서가 고정 시간 순서를 어겼으면 더 길어져도 시간 순서를 지킨 순서 (백엔드와 같은 30분 → 34분)", () => {
    const result = suggestRoute([stop("A", 127.0), stop("C", 127.01, "12:00"), stop("D", 127.02, "11:00")]);
    expect(result).toEqual({ itemIds: ["A", "D", "C"], currentMinutes: 30, suggestedMinutes: 34, improved: true, estimated: true, walkingLimited: false });
  });

  it("1번 장소의 시간은 따지지 않는다", () => {
    const result = suggestRoute([stop("A", 127.0, "15:00"), stop("C", 127.01, "10:00"), stop("D", 127.02)]);
    expect(result).toMatchObject({ itemIds: ["A", "C", "D"], improved: false });
  });

  it("이미 가장 짧으면 지금 순서 그대로", () => {
    const result = suggestRoute([stop("A", 127.0), stop("C", 127.01), stop("D", 127.02), stop("B", 127.03)]);
    expect(result).toMatchObject({ itemIds: ["A", "C", "D", "B"], improved: false, currentMinutes: 45, suggestedMinutes: 45 });
  });

  it("장소가 없거나 하나면 0분", () => {
    expect(suggestRoute([])).toMatchObject({ itemIds: [], currentMinutes: 0, improved: false });
    expect(suggestRoute([stop("A", 127.0)])).toMatchObject({ itemIds: ["A"], currentMinutes: 0 });
  });

  it("구간 (#405): 순서대로 직선 어림 구간, 경로는 두 점, 합계는 구간 시간의 합", () => {
    const result = routeLegs([stop("A", 127.0), stop("C", 127.01), stop("B", 127.03)]);
    expect(result.legs.map((l) => [l.fromItemId, l.toItemId, l.minutes, l.estimated])).toEqual([
      ["A", "C", 15, true],
      ["C", "B", 19, true],
    ]);
    expect(result.legs[0].path).toEqual([
      { lat: 37.5, lng: 127.0 },
      { lat: 37.5, lng: 127.01 },
    ]);
    expect(result).toMatchObject({ totalMinutes: 34, estimated: true });
    expect(routeLegs([stop("A", 127.0)])).toEqual({ legs: [], totalMinutes: 0, estimated: false });
  });
});
