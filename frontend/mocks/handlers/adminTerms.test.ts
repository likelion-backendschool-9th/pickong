import { describe, expect, it } from "vitest";
import { overview } from "./adminTerms.ts";

const now = Date.parse("2026-12-06T03:00:00Z");

describe("약관 현황 mock", () => {
  it("동의 수는 가입 회원보다 많지 않고, 버전은 시행일이 오래된 순이며 겹치지 않는다", () => {
    const { members, types } = overview(now);
    expect(types.map((t) => t.type)).toEqual(["SERVICE", "PRIVACY", "MARKETING"]);
    for (const { versions } of types) {
      expect(new Set(versions.map((v) => v.version)).size).toBe(versions.length);
      const times = versions.map((v) => Date.parse(v.effectiveAt));
      expect(times).toEqual([...times].sort((a, b) => a - b));
      for (const v of versions) expect(v.agreed).toBeLessThanOrEqual(members);
    }
  });

  it("유효한 동의는 가입 회원보다 많지 않고 현재 버전의 동의 이상이다", () => {
    const { members, types } = overview(now);
    for (const { versions, validAgreed } of types) {
      const current = versions.filter((v) => Date.parse(v.effectiveAt) <= now).at(-1)!;
      expect(validAgreed).toBeLessThanOrEqual(members);
      expect(validAgreed).toBeGreaterThanOrEqual(current.agreed);
    }
  });

  it("종류마다 지금 시행 중인 버전이 있고, 서비스 약관에는 시행 예정이 있다", () => {
    const { types } = overview(now);
    for (const { versions } of types) expect(versions.some((v) => Date.parse(v.effectiveAt) <= now)).toBe(true);
    expect(types[0].versions.some((v) => Date.parse(v.effectiveAt) > now && v.requiresReconsent)).toBe(true);
  });

  it("필수 약관은 선택 약관보다 동의가 많다", () => {
    const { types } = overview(now);
    const agreed = (i: number) => types[i].versions.filter((v) => Date.parse(v.effectiveAt) <= now).at(-1)!.agreed;
    expect(agreed(1)).toBeGreaterThan(agreed(2));
  });
});
