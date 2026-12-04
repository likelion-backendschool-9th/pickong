import { describe, expect, it } from "vitest";
import type { Report } from "../../_api/adminApi";
import { arrangeReports, sameTargetCounts } from "./reportList";

const report = (id: string, targetId: string, day: number, reason = "SPAM", targetType = "POST") =>
  ({ id, targetId, targetType, reason, createdAt: `2026-12-0${day}T00:00:00Z` }) as Report;

const list = [report("a", "p1", 1), report("b", "p2", 2, "ETC", "COMMENT"), report("c", "p2", 3, "SPAM", "COMMENT"), report("d", "p1", 4, "SPAM", "COMMENT")];
const ids = (filter: Partial<Parameters<typeof arrangeReports>[1]>) =>
  arrangeReports(list, { targetType: "", reason: "", order: "newest", ...filter }).map((r) => r.id);

describe("신고 목록 정리", () => {
  it("대상 종류와 사유로 거르고 정렬한다", () => {
    expect(ids({})).toEqual(["d", "c", "b", "a"]);
    expect(ids({ order: "oldest", targetType: "COMMENT" })).toEqual(["b", "c", "d"]);
    expect(ids({ reason: "ETC" })).toEqual(["b"]);
  });

  it("종류가 다르면 같은 식별자라도 다른 대상으로 센다", () => {
    const count = sameTargetCounts(list);
    expect([count(list[0]), count(list[1]), count(list[3])]).toEqual([1, 2, 1]);
    expect(ids({ order: "most" })).toEqual(["b", "c", "a", "d"]);
  });
});
