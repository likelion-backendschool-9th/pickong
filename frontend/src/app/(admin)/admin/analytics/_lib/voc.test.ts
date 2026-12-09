import { describe, expect, it } from "vitest";
import type { VocReport } from "../_api/vocApi";
import { busiestSlot, cancelRate, formatMinutes, heatmapLevels, perMember, rankedTypes, repeatRate, resolveRate, summarize, typeLabel, typeResolveRate, typeSeries, verifyVoc, waitingDays } from "./voc";

const report = (patch: Partial<VocReport> = {}): VocReport => ({
  days: 2,
  from: "2026-12-01",
  to: "2026-12-02",
  generatedAt: "2026-12-03T00:00:00+09:00",
  total: 5,
  previousTotal: 3,
  byType: [
    { type: "ACCOUNT", count: 1, previousCount: 0, resolved: 1, pending: 0, cancelled: 0, avgResolveMinutes: 10 },
    { type: "PLACE", count: 0, previousCount: 0, resolved: 0, pending: 0, cancelled: 0, avgResolveMinutes: null },
    { type: "CONTENT", count: 0, previousCount: 2, resolved: 0, pending: 0, cancelled: 0, avgResolveMinutes: null },
    { type: "PAYMENT", count: 3, previousCount: 0, resolved: 2, pending: 1, cancelled: 0, avgResolveMinutes: 60 },
    { type: "OTHER", count: 1, previousCount: 1, resolved: 0, pending: 0, cancelled: 1, avgResolveMinutes: null },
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
  members: { inquirers: 4, repeat: 1 },
  resolveTimes: { within1h: 1, within1d: 2, within3d: 0, over3d: 0 },
  heatmap: Array.from({ length: 7 }, (_, day) => Array.from({ length: 24 }, (_, hour) => day === 1 && hour === 10 ? 5 : 0)),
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
    expect(verifyVoc(report({ total: 6 }))).toEqual(["유형별 합계와 접수 수", "상태별 합계와 접수 수", "일별 합계와 접수 수", "요일별 시간대 합계와 접수 수"]);
    expect(verifyVoc(report({ byAdmin: [{ adminName: null, resolved: 1 }] }))).toEqual(["관리자별 처리 합계와 처리 완료 수"]);
    expect(verifyVoc(report({ days: 7 }))).toEqual(["일별 날짜 수와 기간"]);
    expect(verifyVoc(report({ previousTotal: 9 }))).toEqual(["유형별 앞 기간 합계와 앞 기간 접수 수"]);
    expect(verifyVoc(report({ members: { inquirers: 2, repeat: 3 } }))).toEqual(["문의한 회원 수"]);
    expect(verifyVoc(report({ members: { inquirers: 9, repeat: 1 } }))).toEqual(["문의한 회원 수"]);
    expect(verifyVoc(report({ resolveTimes: { within1h: 0, within1d: 0, within3d: 0, over3d: 0 } }))).toContain("처리 시간 구간 합계와 처리 완료 수");
    expect(verifyVoc(report({ heatmap: [[5]] }))).toContain("요일별 시간대 크기");
    const broken = report();
    broken.byType[3] = { ...broken.byType[3], pending: 0 };
    expect(verifyVoc(broken)).toContain("유형별 처리 상태 합계와 접수 수");
  });
});

describe("시간대 분석", () => {
  it("최댓값이 0이면 모두 0단계이고 값은 최대 4단계", () => {
    expect(heatmapLevels([[0, 0]])).toEqual([[0, 0]]);
    expect(heatmapLevels([[0, 1, 2, 3, 4]])).toEqual([[0, 1, 2, 3, 4]]);
  });
  it("가장 많은 한국 시간 칸을 찾는다", () => {
    expect(busiestSlot(report().heatmap)).toEqual({ weekday: "화", hour: 10, count: 5 });
    expect(busiestSlot([[0]])).toBeNull();
  });
  it("표본이 적으면 붐비는 시간 문장을 쓰지 않고 느린 처리만 있을 때 표시한다", () => {
    expect(summarize(report()).some((line) => line.includes("화요일 10시"))).toBe(true);
    const small = report({ total: 2, heatmap: [[2]] });
    expect(summarize(small).some((line) => line.includes("몰리는"))).toBe(false);
    expect(summarize(report()).some((line) => line.includes("3일 넘게"))).toBe(false);
    expect(summarize(report({ resolveTimes: { within1h: 0, within1d: 2, within3d: 0, over3d: 1 } }))).toContain("3일 넘게 걸린 문의가 1건(33.3%)이에요.");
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

describe("회원과 비율 계산", () => {
  it("재문의율은 문의한 회원 중 두 번 이상 문의한 비율이고 회원이 없으면 null", () => {
    expect(repeatRate({ inquirers: 4, repeat: 1 })).toBe(25);
    expect(repeatRate({ inquirers: 0, repeat: 0 })).toBeNull();
  });

  it("회원 한 명당 문의 수와 취소율, 유형별 처리율", () => {
    expect(perMember(5, 4)).toBe(1.3);
    expect(perMember(5, 0)).toBeNull();
    expect(cancelRate({ pending: 1, resolved: 3, cancelled: 1 })).toBe(20);
    expect(cancelRate({ pending: 0, resolved: 0, cancelled: 0 })).toBeNull();
    expect(typeResolveRate({ resolved: 2, pending: 1 })).toBe(66.7);
    expect(typeResolveRate({ resolved: 0, pending: 0 })).toBeNull();
  });
});

describe("summarize", () => {
  it("문의가 없으면 문장도 없다", () => {
    expect(summarize(report({ total: 0 }))).toEqual([]);
  });

  it("가장 많은 유형, 가장 늘어난 유형, 재문의를 말한다", () => {
    const lines = summarize(report());
    expect(lines[0]).toBe("결제 문의가 가장 많아요. 전체의 60%, 3건이에요.");
    // 결제는 앞 기간 0건이라 비율 없이 늘어난 건수만, 앞 기간 표본이 적으면 퍼센트를 붙이지 않음
    expect(lines[1]).toBe("결제 문의가 앞 기간보다 3건 늘었어요.");
    expect(lines.at(-1)).toBe("문의한 회원 4명 중 1명(25%)이 두 번 이상 문의했어요. 회원 수가 적어 참고만 하세요.");
  });

  it("앞 기간 표본이 충분하면 증가율을 붙인다", () => {
    const r = report();
    r.byType[3] = { ...r.byType[3], previousCount: 3 };
    r.byType[2] = { ...r.byType[2], previousCount: 0 };
    r.byType[4] = { ...r.byType[4], previousCount: 0 };
    r.previousTotal = 3;
    r.byType[3] = { ...r.byType[3], count: 6, resolved: 5 };
    r.total = 8;
    expect(summarize(r)[1]).toContain("(100%)");
  });

  it("늘어난 유형이 없으면 그렇게 말한다", () => {
    const r = report({ previousTotal: 5 });
    r.byType = r.byType.map((t) => ({ ...t, previousCount: t.count + 1 }));
    expect(summarize(r)).toContain("앞 기간보다 늘어난 유형이 없어요.");
  });

  it("앞 기간 접수가 없으면 증감 문장을 쓰지 않는다", () => {
    const r = report({ previousTotal: 0 });
    r.byType = r.byType.map((t) => ({ ...t, previousCount: 0 }));
    expect(summarize(r).some((l) => l.includes("앞 기간"))).toBe(false);
  });

  it("처리 시간 비교는 표본이 충분한 유형이 둘 이상일 때만 한다", () => {
    expect(summarize(report()).some((l) => l.includes("처리 시간이 가장 긴"))).toBe(false);
    const r = report();
    r.byType[0] = { ...r.byType[0], resolved: 3, avgResolveMinutes: 30 };
    r.byType[3] = { ...r.byType[3], resolved: 4, avgResolveMinutes: 300 };
    expect(summarize(r)).toContain("처리 시간이 가장 긴 유형은 결제 문의예요. 평균 5시간이 걸려요.");
  });
});
