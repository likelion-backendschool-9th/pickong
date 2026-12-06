import { describe, expect, it } from "vitest";
import type { TermsOverview, TermsVersion } from "../_api/termsApi";
import { daysUntil, formatRate, rate, typeSummary, verifyTerms, versionStates } from "./terms";

const NOW = "2026-12-06T03:00:00Z";
const version = (v: string, effectiveAt: string, agreed: number, patch: Partial<TermsVersion> = {}): TermsVersion => ({
  version: v, title: "서비스 이용약관", effectiveAt, required: true, requiresReconsent: false, contentUrl: "/terms/service", agreed, ...patch,
});
const overview = (versions: TermsVersion[], members = 100): TermsOverview => ({ generatedAt: NOW, members, types: [{ type: "SERVICE", versions }] });

describe("약관 현황 계산", () => {
  it("시행일이 지난 것 중 가장 늦은 버전이 시행 중이고, 아직 안 된 것은 시행 예정", () => {
    const versions = [version("1.0", "2026-11-01T00:00:00+09:00", 90), version("1.1", "2026-11-25T00:00:00+09:00", 80), version("1.2", "2026-12-20T00:00:00+09:00", 0)];
    expect(versionStates(versions, NOW)).toEqual(["PAST", "CURRENT", "UPCOMING"]);
  });

  it("시행 중인 버전이 없으면 모두 시행 예정", () => {
    expect(versionStates([version("1.0", "2026-12-20T00:00:00+09:00", 0)], NOW)).toEqual(["UPCOMING"]);
  });

  it("종류별 요약: 현재 버전 동의 수와 미동의 수, 다음 시행 예정", () => {
    const versions = [version("1.0", "2026-11-01T00:00:00+09:00", 90), version("1.1", "2026-11-25T00:00:00+09:00", 80), version("1.2", "2026-12-20T00:00:00+09:00", 0)];
    const summary = typeSummary(versions, 100, NOW);
    expect(summary.current?.version).toBe("1.1");
    expect(summary.upcoming?.version).toBe("1.2");
    expect(summary).toMatchObject({ agreed: 80, notAgreed: 20, agreeRate: 80 });
  });

  it("시행 중인 버전이 없으면 동의 0명으로 계산", () => {
    const summary = typeSummary([version("1.0", "2026-12-20T00:00:00+09:00", 0)], 100, NOW);
    expect(summary.current).toBeNull();
    expect(summary.upcoming?.version).toBe("1.0");
    expect(summary.notAgreed).toBe(100);
  });

  it("비율과 남은 날", () => {
    expect(rate(1, 3)).toBe(33.3);
    expect(rate(1, 0)).toBeNull();
    expect(formatRate(null)).toBe("-");
    expect(daysUntil("2026-12-20T00:00:00+09:00", NOW)).toBe(14);
    expect(daysUntil("2026-12-01T00:00:00+09:00", NOW)).toBe(0);
  });
});

describe("서버 숫자 확인", () => {
  const ok = [version("1.0", "2026-11-01T00:00:00+09:00", 90)];

  it("맞으면 비어 있음", () => {
    expect(verifyTerms(overview(ok))).toEqual([]);
  });

  it("동의 수가 회원보다 많거나, 버전이 겹치거나, 순서가 틀리거나, 시행 중이 없으면 알림", () => {
    expect(verifyTerms(overview([version("1.0", "2026-11-01T00:00:00+09:00", 101)]))).toEqual(["서비스 이용약관의 동의 회원 수가 가입 회원보다 많음"]);
    expect(verifyTerms(overview([...ok, version("1.0", "2026-11-25T00:00:00+09:00", 5)]))).toEqual(["서비스 이용약관의 버전이 겹침"]);
    expect(verifyTerms(overview([version("1.1", "2026-11-25T00:00:00+09:00", 5), version("1.0", "2026-11-01T00:00:00+09:00", 5)]))).toEqual(["서비스 이용약관의 버전이 시행일 순서가 아님"]);
    expect(verifyTerms(overview([version("1.0", "2026-12-20T00:00:00+09:00", 0)]))).toEqual(["서비스 이용약관에 시행 중인 버전이 없음"]);
  });
});
