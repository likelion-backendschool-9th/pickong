import { describe, expect, it } from "vitest";
import { pushSupportOf, type PushEnvironment } from "./pushSupport";

const desktop: PushEnvironment = {
  configured: true,
  userAgent: "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36",
  standalone: false,
  hasPushApis: true,
  maxTouchPoints: 0,
};
const iphone = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1";
const ipad = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15";

describe("pushSupportOf", () => {
  it("설정값이 없으면 다른 것과 상관없이 not-configured", () => {
    expect(pushSupportOf({ ...desktop, configured: false })).toBe("not-configured");
  });

  it("데스크톱 · Android 브라우저는 API가 있으면 supported, 없으면 unsupported", () => {
    expect(pushSupportOf(desktop)).toBe("supported");
    expect(pushSupportOf({ ...desktop, hasPushApis: false })).toBe("unsupported");
  });

  it("iPhone · iPad는 홈 화면 앱이 아니면 needs-install, 홈 화면 앱이면 API로 판단", () => {
    expect(pushSupportOf({ ...desktop, userAgent: iphone, hasPushApis: false })).toBe("needs-install");
    expect(pushSupportOf({ ...desktop, userAgent: ipad, maxTouchPoints: 5 })).toBe("needs-install");
    expect(pushSupportOf({ ...desktop, userAgent: iphone, standalone: true })).toBe("supported");
    expect(pushSupportOf({ ...desktop, userAgent: iphone, standalone: true, hasPushApis: false })).toBe("unsupported");
  });

  it("터치가 없는 Mac Safari는 iPad로 보지 않음", () => {
    expect(pushSupportOf({ ...desktop, userAgent: ipad })).toBe("supported");
  });
});
