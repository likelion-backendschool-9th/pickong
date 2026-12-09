import { describe, expect, it } from "vitest";
import { homeReselectAction, TOP_THRESHOLD } from "./homeReselect";

describe("homeReselectAction (#612)", () => {
  it("스크롤돼 있으면 맨 위로만 올림 (새로고침 중이어도)", () => {
    expect(homeReselectAction({ scrollY: 600, refreshing: false })).toBe("scroll-top");
    expect(homeReselectAction({ scrollY: TOP_THRESHOLD + 1, refreshing: true })).toBe("scroll-top");
  });

  it("이미 맨 위면 새로고침", () => {
    expect(homeReselectAction({ scrollY: 0, refreshing: false })).toBe("refresh");
    expect(homeReselectAction({ scrollY: TOP_THRESHOLD, refreshing: false })).toBe("refresh");
  });

  it("새로고침 중에 또 누르면 무시", () => {
    expect(homeReselectAction({ scrollY: 0, refreshing: true })).toBe("ignore");
  });
});
