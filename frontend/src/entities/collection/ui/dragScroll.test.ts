import { describe, expect, it } from "vitest";
import { inertiaStep, recentSamples, releaseVelocity } from "./dragScroll";

describe("recentSamples", () => {
  it("최근 100ms 안의 움직임만 남긴다", () => {
    const samples = [{ t: 0, x: 0 }, { t: 150, x: 30 }, { t: 220, x: 50 }];
    expect(recentSamples(samples, 240)).toEqual([{ t: 150, x: 30 }, { t: 220, x: 50 }]);
  });
});

describe("releaseVelocity", () => {
  it("최근 움직임의 처음과 끝으로 속도를 잰다 (오른쪽이 +)", () => {
    expect(releaseVelocity([{ t: 100, x: 0 }, { t: 120, x: 10 }, { t: 140, x: 20 }], 145)).toBe(0.5);
    expect(releaseVelocity([{ t: 100, x: 20 }, { t: 140, x: 0 }], 145)).toBe(-0.5);
  });

  it("오래된 움직임은 빼고 잰다", () => {
    expect(releaseVelocity([{ t: 0, x: 0 }, { t: 200, x: 100 }, { t: 240, x: 120 }], 245)).toBe(0.5);
  });

  it("기록이 하나뿐이면 0", () => {
    expect(releaseVelocity([{ t: 100, x: 10 }], 110)).toBe(0);
  });

  it("멈췄다가 놓으면 0", () => {
    expect(releaseVelocity([{ t: 100, x: 0 }, { t: 120, x: 30 }], 200)).toBe(0);
  });

  it("너무 빠르면 최대 속도로 자른다", () => {
    expect(releaseVelocity([{ t: 100, x: 0 }, { t: 101, x: 500 }], 102)).toBe(4);
    expect(releaseVelocity([{ t: 100, x: 500 }, { t: 101, x: 0 }], 102)).toBe(-4);
  });
});

describe("inertiaStep", () => {
  it("프레임마다 속도가 줄고, 같은 방향으로 움직인다", () => {
    const step = inertiaStep(1, 16);
    expect(step.done).toBe(false);
    expect(step.velocity).toBeGreaterThan(0);
    expect(step.velocity).toBeLessThan(1);
    expect(step.distance).toBeGreaterThan(0);
    expect(inertiaStep(-1, 16).distance).toBeLessThan(0);
  });

  it("충분히 느려지면 멈춘다", () => {
    expect(inertiaStep(0.01, 16)).toEqual({ distance: 0, velocity: 0, done: true });
  });

  it("최대 속도로 놓아도 유한한 거리에서 몇 초 안에 멈춘다", () => {
    let v = 4;
    let total = 0;
    let elapsed = 0;
    for (;;) {
      const step = inertiaStep(v, 16);
      if (step.done) break;
      total += step.distance;
      v = step.velocity;
      elapsed += 16;
    }
    expect(elapsed).toBeLessThan(2000);
    expect(total).toBeGreaterThan(300);
    expect(total).toBeLessThan(1000);
  });
});
