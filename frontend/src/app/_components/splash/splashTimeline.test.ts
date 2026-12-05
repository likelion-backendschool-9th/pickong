import { describe, expect, it } from "vitest";
import { SPLASH_TIMING, splashStyle, splashTotalMs } from "./splashTimeline";

const vars = (speed?: number) => splashStyle(speed);

describe("splashTimeline", () => {
  it("요구한 단계 순서를 지킵니다 (등장 → 점프 → 착지 → 글자 → 사라짐)", () => {
    const t = SPLASH_TIMING;
    expect(t.appearAt + t.appearMs).toBeLessThanOrEqual(t.jumpAt);
    expect(t.jumpAt).toBeLessThan(t.landAt);
    expect(t.landAt).toBeLessThan(t.titleAt);
    expect(t.titleAt).toBeLessThan(t.sloganAt);
    expect(t.sloganAt + t.textMs).toBeLessThanOrEqual(t.exitAt);
    expect(t.blinkAt + t.blinkMs).toBeLessThanOrEqual(t.exitAt);
  });

  it("전체 길이는 1.5~1.8초 목표 안입니다", () => {
    expect(splashTotalMs()).toBeGreaterThanOrEqual(1500);
    expect(splashTotalMs()).toBeLessThanOrEqual(1800);
  });

  it("착지 효과는 모두 착지 시점을 기준으로 시작합니다", () => {
    const v = vars();
    expect(v["--sp-land-at"]).toBe("700ms");
    expect(v["--sp-jump-dur"]).toBe("400ms");
    expect(v["--sp-ring-inner-at"]).toBe("700ms");
    expect(v["--sp-ring-outer-at"]).toBe("750ms");
    expect(v["--sp-ray-3-at"]).toBe("840ms");
  });

  it("speed로 모든 시간을 같은 비율로 늘립니다 (개발용 느리게 보기)", () => {
    const v = vars(0.5);
    expect(v["--sp-land-at"]).toBe("1400ms");
    expect(v["--sp-exit-dur"]).toBe("600ms");
    expect(v["--sp-impact-x"]).toBe(1.14);
    expect(splashTotalMs(undefined, 0.5)).toBe(3600);
  });
});
