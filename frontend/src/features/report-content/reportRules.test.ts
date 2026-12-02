import { describe, expect, it } from "vitest";
import { REPORT_DETAIL_MAX, reportDetailError } from "./reportRules";

describe("신고 상세 내용", () => {
  it("기타가 아니면 비워도 된다", () => {
    expect(reportDetailError("SPAM", "")).toBeNull();
    expect(reportDetailError(null, "")).toBeNull();
  });

  it("기타는 공백만 있으면 안 된다", () => {
    expect(reportDetailError("ETC", "   ")).toBe("신고 내용을 입력해 주세요.");
    expect(reportDetailError("ETC", "광고 같아요")).toBeNull();
  });

  it("500자(이모지도 한 글자)까지 쓸 수 있다", () => {
    expect(reportDetailError("ABUSE", "😀".repeat(REPORT_DETAIL_MAX))).toBeNull();
    expect(reportDetailError("ABUSE", "가".repeat(REPORT_DETAIL_MAX + 1))).toBe("신고 내용은 500자까지 쓸 수 있어요.");
  });
});
