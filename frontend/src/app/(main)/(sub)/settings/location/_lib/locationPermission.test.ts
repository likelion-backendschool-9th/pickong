import { describe, expect, it } from "vitest";
import { describeLocationPermission, toLocationPermission } from "./locationPermission";

describe("위치 권한 상태", () => {
  it("Permissions API 값을 그대로 쓰고, 모르는 값은 확인할 수 없음", () => {
    expect(toLocationPermission("granted")).toBe("granted");
    expect(toLocationPermission("denied")).toBe("denied");
    expect(toLocationPermission("prompt")).toBe("prompt");
    expect(toLocationPermission("something-new")).toBe("unknown");
  });

  it("아직 묻지 않았거나 확인할 수 없을 때만 요청 버튼을 보여 줌 (거부는 브라우저 설정에서만 바꿀 수 있음)", () => {
    expect(describeLocationPermission("prompt").canRequest).toBe(true);
    expect(describeLocationPermission("unknown").canRequest).toBe(true);
    expect(describeLocationPermission("granted").canRequest).toBe(false);
    expect(describeLocationPermission("denied").canRequest).toBe(false);
    expect(describeLocationPermission("unavailable").canRequest).toBe(false);
  });

  it("거부는 경고로 보여 줌", () => {
    expect(describeLocationPermission("denied")).toMatchObject({ label: "허용 안 함", tone: "warning" });
    expect(describeLocationPermission("granted")).toMatchObject({ label: "허용됨", tone: "ok" });
  });
});
