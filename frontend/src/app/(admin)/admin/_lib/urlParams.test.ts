import { describe, expect, it } from "vitest";
import { applySearchChanges, dateOf, monthParam, numberOf, oneOf, pageOf, pageParam } from "./urlParams";

describe("주소의 화면 상태 읽기", () => {
  it("허용한 값만 쓰고 아니면 기본값", () => {
    expect(oneOf("DONE", ["SCHEDULED", "DONE"] as const, "SCHEDULED")).toBe("DONE");
    expect(oneOf("nope", ["SCHEDULED", "DONE"] as const, "SCHEDULED")).toBe("SCHEDULED");
    expect(oneOf(null, ["SCHEDULED", "DONE"] as const, "SCHEDULED")).toBe("SCHEDULED");
    expect(numberOf("30", [0, 7, 30], 0)).toBe(30);
    expect(numberOf("31", [0, 7, 30], 0)).toBe(0);
    expect(numberOf("-7", [0, 7, 30], 0)).toBe(0);
    expect(numberOf("7.5", [0, 7, 30], 0)).toBe(0);
    expect(numberOf(null, [0, 7, 30], 7)).toBe(7);
  });

  it("쪽 번호는 주소에서 1부터, 화면에서 0부터이고 잘못된 값은 첫 쪽", () => {
    expect(pageOf("3")).toBe(2);
    expect(pageOf(null)).toBe(0);
    for (const bad of ["0", "-1", "abc", "1.5", "", "9999999"]) expect(pageOf(bad)).toBe(0);
    expect(pageParam(0)).toBe("1");
    expect(pageOf(pageParam(4))).toBe(4);
  });

  it("검색어와 쪽 번호를 한 번에 바꿔도 기존 필터는 남음", () => {
    const next = new URLSearchParams(applySearchChanges("page=3&filter=REPORTED", [
      { name: "q", value: "안녕" },
      { name: "page", value: "1", defaultValue: "1" },
    ]));
    expect(next.get("q")).toBe("안녕");
    expect(next.get("filter")).toBe("REPORTED");
    expect(next.has("page")).toBe(false);
  });

  it("날짜와 달은 실제 있는 값만", () => {
    expect(dateOf("2026-02-28")).toBe("2026-02-28");
    expect(dateOf("2026-02-30")).toBe("");
    expect(dateOf("2026-2-3")).toBe("");
    expect(dateOf(null)).toBe("");
    expect(monthParam("2026-12")).toBe("2026-12");
    expect(monthParam("2026-13")).toBe("");
    expect(monthParam("2026-00")).toBe("");
  });
});
