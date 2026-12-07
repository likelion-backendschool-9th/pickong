import { describe, expect, it } from "vitest";
import { browserLabel, eventLabel, ipError } from "./accessLabels";

describe("접속 기록 표시 (#502)", () => {
  it("실패는 사유를 붙인다", () => {
    expect(eventLabel({ event: "LOGIN_SUCCESS", failureReason: null })).toBe("로그인");
    expect(eventLabel({ event: "LOGIN_FAILURE", failureReason: "BLOCKED_IP" })).toBe("로그인 실패 · 차단된 IP");
    expect(eventLabel({ event: "LOGIN_FAILURE", failureReason: "NEW_REASON" as never })).toBe("로그인 실패 · NEW_REASON");
  });

  it("브라우저 정보를 짧게 줄인다", () => {
    expect(browserLabel("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"))
      .toBe("Chrome · macOS");
    expect(browserLabel("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36 Edg/131.0")).toBe("Edge · Windows");
    expect(browserLabel("curl/8.4.0")).toBe("curl/8.4.0");
    expect(browserLabel(null)).toBe("-");
  });

  it("IP는 주소 하나만 받는다", () => {
    expect(ipError(" 203.0.113.7 ")).toBeNull();
    expect(ipError("2001:db8::1")).toBeNull();
    expect(ipError("")).toContain("입력");
    expect(ipError("256.1.1.1")).not.toBeNull();
    expect(ipError("10.0.0.0/8")).not.toBeNull();
    expect(ipError("example.com")).not.toBeNull();
  });
});
