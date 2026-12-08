import { describe, expect, it } from "vitest";
import type { VocReport } from "../_api/vocApi";
import { formatMinutes, rankedTypes, resolveRate, typeLabel, typeSeries, verifyVoc, waitingDays } from "./voc";

const report = (patch: Partial<VocReport> = {}): VocReport => ({
  days: 2,
  from: "2026-12-01",
  to: "2026-12-02",
  generatedAt: "2026-12-03T00:00:00+09:00",
  total: 5,
  previousTotal: 3,
  byType: [
    { type: "ACCOUNT", count: 1 },
    { type: "PLACE", count: 0 },
    { type: "CONTENT", count: 0 },
    { type: "PAYMENT", count: 3 },
    { type: "OTHER", count: 1 },
  ],
  daily: [
    { date: "2026-12-01", byType: { PAYMENT: 2, ACCOUNT: 1 } },
    { date: "2026-12-02", byType: { PAYMENT: 1, OTHER: 1 } },
  ],
  status: { pending: 1, resolved: 3, cancelled: 1 },
  avgResolveMinutes: 90,
  oldestPendingAt: "2026-12-01T10:00:00+09:00",
  staleCount: 1,
  byAdmin: [{ adminName: "관리자", resolved: 3 }],
  ...patch,
});

describe("formatMinutes", () => {
  it("처리한 문의가 없거나 값이 이상하면 -", () => {
    expect(formatMinutes(null)).toBe("-");
    expect(formatMinutes(-1)).toBe("-");
    expect(formatMinutes(Number.NaN)).toBe("-");
  });

  it("분, 시간, 일로 읽기 쉽게 바꿈", () => {
    expect(formatMinutes(0)).toBe("0분");
    expect(formatMinutes(59.6)).toBe("1시간");
    expect(formatMinutes(90)).toBe("1시간 30분");
    expect(formatMinutes(120)).toBe("2시간");
    expect(formatMinutes(1440)).toBe("1일");
    expect(formatMinutes(1500)).toBe("1일 1시간");
  });
});

describe("resolveRate", () => {
  it("취소를 빼고 처리 완료 비율을 소수 첫째 자리까지 계산", () => {
    expect(resolveRate({ pending: 1, resolved: 3, cancelled: 9 })).toBe(75);
    expect(resolveRate({ pending: 2, resolved: 1, cancelled: 0 })).toBe(33.3);
  });

  it("처리할 문의가 없으면 null", () => {
    expect(resolveRate({ pending: 0, resolved: 0, cancelled: 4 })).toBeNull();
  });
});

describe("유형 순서와 층", () => {
  it("많은 순이고 같으면 계약 순서", () => {
    expect(rankedTypes(report().byType).map((t) => t.type)).toEqual(["PAYMENT", "ACCOUNT", "OTHER", "PLACE", "CONTENT"]);
  });

  it("층 값이 날짜 순서로 나오고 없는 날은 0", () => {
    const layers = typeSeries(report().daily, report().byType);
    expect(layers[0]).toEqual({ label: "결제", values: [2, 1] });
    expect(layers[1]).toEqual({ label: "계정", values: [1, 0] });
    expect(layers).toHaveLength(5);
  });

  it("색을 주는 수를 넘으면 나머지를 기타 하나로 접음", () => {
    const layers = typeSeries(report().daily, report().byType, 2);
    expect(layers).toHaveLength(3);
    expect(layers[2]).toEqual({ label: "기타", other: true, values: [0, 1] });
  });

  it("모르는 유형은 기타로 표시", () => {
    expect(typeLabel("SOMETHING_NEW")).toBe("기타");
    expect(typeLabel("PAYMENT")).toBe("결제");
  });
});

describe("verifyVoc", () => {
  it("맞는 응답은 통과", () => {
    expect(verifyVoc(report())).toEqual([]);
  });

  it("합계가 어긋난 곳을 알려 줌", () => {
    expect(verifyVoc(report({ total: 6 }))).toEqual(["유형별 합계와 접수 수", "상태별 합계와 접수 수", "일별 합계와 접수 수"]);
    expect(verifyVoc(report({ byAdmin: [{ adminName: null, resolved: 1 }] }))).toEqual(["관리자별 처리 합계와 처리 완료 수"]);
    expect(verifyVoc(report({ days: 7 }))).toEqual(["일별 날짜 수와 기간"]);
  });
});

describe("waitingDays", () => {
  it("가장 오래 기다린 문의의 일수를 내림해서 셈", () => {
    expect(waitingDays("2026-12-01T10:00:00+09:00", "2026-12-04T09:00:00+09:00")).toBe(2);
    expect(waitingDays("2026-12-01T10:00:00+09:00", "2026-12-04T10:00:00+09:00")).toBe(3);
  });

  it("없거나 이상한 값이면 0", () => {
    expect(waitingDays(null, "2026-12-04T10:00:00+09:00")).toBe(0);
    expect(waitingDays("2026-12-05T10:00:00+09:00", "2026-12-04T10:00:00+09:00")).toBe(0);
    expect(waitingDays("not-a-date", "2026-12-04T10:00:00+09:00")).toBe(0);
  });
});
