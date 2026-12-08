import { describe, expect, it } from "vitest";
import { hasSessionHint, PRE_REFRESH_INTERVAL_MS, REFRESH_MARGIN_SECONDS, shouldRefreshBeforeRequest } from "./sessionHint";

const exp = 1_800_000_000; // Access 만료 시각(epoch 초)
const at = (seconds: number) => seconds * 1000;

describe("shouldRefreshBeforeRequest", () => {
  it("표시 쿠키가 없으면(비로그인) 미리 재발급하지 않는다", () => {
    expect(shouldRefreshBeforeRequest(null, at(exp + 100))).toBe(false);
  });

  it("값이 숫자가 아니면(빈 값 · 변조) 미리 재발급하지 않는다", () => {
    for (const hint of ["", "abc", "-1", "1.5", " 1800000000"]) {
      expect(shouldRefreshBeforeRequest(hint, at(exp + 100))).toBe(false);
    }
  });

  it("만료까지 여유가 있으면 재발급하지 않는다", () => {
    expect(shouldRefreshBeforeRequest(String(exp), at(exp - REFRESH_MARGIN_SECONDS) - 1)).toBe(false);
  });

  it("만료 30초 전부터, 그리고 만료된 뒤에는 재발급한다", () => {
    expect(shouldRefreshBeforeRequest(String(exp), at(exp - REFRESH_MARGIN_SECONDS))).toBe(true);
    expect(shouldRefreshBeforeRequest(String(exp), at(exp + 3600))).toBe(true);
  });

  it("마지막 시도 뒤 60초 안이면 다시 시도하지 않는다 (기기 시계가 빠를 때 요청마다 재발급하지 않게)", () => {
    const now = at(exp + 100);
    expect(shouldRefreshBeforeRequest(String(exp), now, now - PRE_REFRESH_INTERVAL_MS + 1)).toBe(false);
    expect(shouldRefreshBeforeRequest(String(exp), now, now - PRE_REFRESH_INTERVAL_MS)).toBe(true);
  });
});

describe("hasSessionHint", () => {
  it("표시 쿠키가 없으면 로그인 상태가 아니다", () => {
    expect(hasSessionHint(null)).toBe(false);
    expect(hasSessionHint(undefined)).toBe(false);
  });

  it("값이 숫자가 아니면(빈 값 · 변조) 로그인 상태가 아니다", () => {
    for (const hint of ["", "abc", "-1", "1.5", " 1800000000"]) {
      expect(hasSessionHint(hint)).toBe(false);
    }
  });

  it("Access 만료 시각이 들어 있으면 이미 지났어도 로그인 상태다 (피드에서 재발급)", () => {
    expect(hasSessionHint(String(exp))).toBe(true);
    expect(hasSessionHint("1")).toBe(true);
  });
});
