import { describe, expect, it } from "vitest";
import { fitWithin, MAX_IMAGE_EDGE } from "./image";

describe("fitWithin", () => {
  it("긴 변이 최대보다 작거나 같으면 그대로 둔다 (키우지 않음)", () => {
    expect(fitWithin(800, 600)).toEqual({ width: 800, height: 600 });
    expect(fitWithin(MAX_IMAGE_EDGE, 100)).toEqual({ width: MAX_IMAGE_EDGE, height: 100 });
  });

  it("가로 사진은 가로를 최대로 맞추고 비율을 유지한다", () => {
    expect(fitWithin(4032, 3024)).toEqual({ width: 2048, height: 1536 });
  });

  it("세로 사진은 세로를 최대로 맞춘다", () => {
    expect(fitWithin(3024, 4032)).toEqual({ width: 1536, height: 2048 });
  });

  it("아주 긴 사진도 짧은 변이 0이 되지 않는다", () => {
    expect(fitWithin(100000, 10, 2048).height).toBeGreaterThanOrEqual(1);
  });
});
