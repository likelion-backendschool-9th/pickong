import { describe, expect, it } from "vitest";
import { limitState } from "./apiUsage";

describe("API 한도", () => {
  it("80%와 100%에서 단계가 바뀌고, 한도가 없으면 판단하지 않는다", () => {
    expect([limitState(799, 1000)?.level, limitState(800, 1000)?.level, limitState(1000, 1000)?.level]).toEqual(["ok", "warn", "over"]);
    expect(limitState(5, null)).toBeNull();
  });
});
