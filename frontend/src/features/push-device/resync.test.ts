import { describe, expect, it } from "vitest";
import { RESYNC_INTERVAL_MS, shouldResync } from "./resync";

describe("shouldResync", () => {
  const last = Date.UTC(2026, 11, 4, 9, 0, 0);

  it("하루가 안 지났으면 다시 등록하지 않는다", () => {
    expect(shouldResync(last, last)).toBe(false);
    expect(shouldResync(last, last + RESYNC_INTERVAL_MS - 1)).toBe(false);
  });

  it("정확히 하루가 지났거나 그보다 오래면 다시 등록한다", () => {
    expect(shouldResync(last, last + RESYNC_INTERVAL_MS)).toBe(true);
    expect(shouldResync(last, last + 3 * RESYNC_INTERVAL_MS)).toBe(true);
  });
});
