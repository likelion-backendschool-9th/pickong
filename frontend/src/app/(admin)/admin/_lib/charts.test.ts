import { describe, expect, it } from "vitest";
import { fillMonths, foldSlices, monthLabel, niceMax, percentOf } from "./charts";

describe("차트 계산", () => {
  it("큰 순으로 정렬하고 0인 항목은 뺀다", () => {
    expect(foldSlices([{ label: "a", value: 1 }, { label: "b", value: 0 }, { label: "c", value: 3 }]).map((s) => s.label)).toEqual(["c", "a"]);
  });

  it("max개를 넘으면 나머지를 기타로 묶고 합은 그대로", () => {
    const slices = Array.from({ length: 8 }, (_, i) => ({ label: `s${i}`, value: 10 - i }));
    const folded = foldSlices(slices, 3);
    expect(folded.map((s) => s.label)).toEqual(["s0", "s1", "s2", "기타"]);
    expect(folded[3]).toMatchObject({ value: 7 + 6 + 5 + 4 + 3, other: true });
    expect(folded.reduce((t, s) => t + s.value, 0)).toBe(slices.reduce((t, s) => t + s.value, 0));
  });

  it("나머지가 하나뿐이면 이름은 두고 회색 칸으로만 구분한다", () => {
    const slices = Array.from({ length: 4 }, (_, i) => ({ label: `s${i}`, value: 4 - i }));
    expect(foldSlices(slices, 3)).toEqual([{ label: "s0", value: 4 }, { label: "s1", value: 3 }, { label: "s2", value: 2 }, { label: "s3", value: 1, other: true }]);
    expect(foldSlices(slices, 4)).toHaveLength(4);
    expect(foldSlices(slices, 4).some((s) => s.other)).toBe(false);
  });

  it("월별 값은 오래된 달부터, 빈 달은 0으로 채우고 해가 바뀌어도 이어진다", () => {
    const filled = fillMonths([{ month: "2026-12", count: 3 }, { month: "2026-10", count: 6 }, { month: "2027-02", count: 1 }]);
    expect(filled.map((m) => m.month)).toEqual(["2026-10", "2026-11", "2026-12", "2027-01", "2027-02"]);
    expect(filled.map((m) => m.count)).toEqual([6, 0, 3, 0, 1]);
    expect(fillMonths([])).toEqual([]);
  });

  it("달 이름과 눈금", () => {
    expect(monthLabel("2026-12")).toBe("12월");
    expect(monthLabel("2027-01")).toBe("2027년 1월");
    expect(monthLabel("2027-01", 0)).toBe("1월");
    expect(percentOf(1, 3)).toBe(33.3);
    expect(percentOf(1, 0)).toBeNull();
    expect(niceMax(3)).toBe(4);
    expect(niceMax(271)).toBe(300);
  });
});
