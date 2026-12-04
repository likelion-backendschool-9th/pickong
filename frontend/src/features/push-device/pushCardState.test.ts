import { describe, expect, it } from "vitest";
import { pushCardState } from "./pushCardState";

describe("pushCardState", () => {
  it("받을 수 없는 환경이 먼저", () => {
    expect(pushCardState("needs-install", "default", false)).toBe("needs-install");
    expect(pushCardState("unsupported", "granted", true)).toBe("unsupported");
    expect(pushCardState("not-configured", "granted", true)).toBe("unsupported");
  });

  it("알림을 막았으면 등록 기록과 상관없이 denied", () => {
    expect(pushCardState("supported", "denied", true)).toBe("denied");
  });

  it("허용 + 등록이면 on, 하나라도 없으면 off", () => {
    expect(pushCardState("supported", "granted", true)).toBe("on");
    expect(pushCardState("supported", "granted", false)).toBe("off");
    expect(pushCardState("supported", "default", true)).toBe("off");
  });
});
