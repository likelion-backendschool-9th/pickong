import { describe, expect, it } from "vitest";
import { bulkVisitTarget, toggledVisitStatus } from "./visitStatus";

describe("toggledVisitStatus", () => {
  it("방문 완료 ↔ 가고 싶은 곳", () => {
    expect(toggledVisitStatus("VISITED")).toBe("WANT_TO_GO");
    expect(toggledVisitStatus("WANT_TO_GO")).toBe("VISITED");
  });
});

describe("bulkVisitTarget", () => {
  const v = (visitStatus: "VISITED" | "WANT_TO_GO") => ({ visitStatus });

  it("모두 방문 완료면 되돌리기", () => {
    expect(bulkVisitTarget([v("VISITED"), v("VISITED")])).toBe("WANT_TO_GO");
  });

  it("하나라도 가고 싶은 곳이면 방문 완료로 표시", () => {
    expect(bulkVisitTarget([v("VISITED"), v("WANT_TO_GO")])).toBe("VISITED");
    expect(bulkVisitTarget([v("WANT_TO_GO")])).toBe("VISITED");
  });

  it("아무것도 고르지 않으면 방문 완료(버튼은 비활성)", () => {
    expect(bulkVisitTarget([])).toBe("VISITED");
  });
});
