import { describe, expect, it } from "vitest";
import { shouldRedirectToFeed } from "./sessionRedirect";

const hint = "1800000000"; // Access 만료 시각(epoch 초)

describe("shouldRedirectToFeed", () => {
  it("로그인 상태 표시가 있으면 피드로 보낸다 (Access가 이미 끝났어도)", () => {
    expect(shouldRedirectToFeed(hint, undefined)).toBe(true);
    expect(shouldRedirectToFeed("1", undefined)).toBe(true);
  });

  it("표시 쿠키가 없거나 형식이 틀리면 보내지 않는다 (재발급 실패로 지워진 뒤 포함)", () => {
    expect(shouldRedirectToFeed(undefined, undefined)).toBe(false);
    expect(shouldRedirectToFeed("", undefined)).toBe(false);
    expect(shouldRedirectToFeed("abc", undefined)).toBe(false);
  });

  it("로그인 실패 안내가 붙어 오면 표시 쿠키가 남아 있어도 보내지 않는다 (재발급 실패 → 로그인 → 피드 반복 이동 방지)", () => {
    expect(shouldRedirectToFeed(hint, "SESSION_EXPIRED")).toBe(false);
    expect(shouldRedirectToFeed(hint, "")).toBe(false);
    expect(shouldRedirectToFeed(hint, ["SESSION_EXPIRED", "OAUTH_FAILED"])).toBe(false);
  });
});
