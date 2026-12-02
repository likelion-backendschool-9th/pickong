import { describe, expect, it } from "vitest";
import { reportBodyNeedsToggle, reportChangeLabel } from "./reportTargetPreview";

describe("report card copy", () => {
  it("게시물과 댓글은 본문 변경, 그 외는 내용 변경이다", () => {
    expect(reportChangeLabel("POST")).toBe("본문 변경 감지");
    expect(reportChangeLabel("COMMENT")).toBe("본문 변경 감지");
    expect(reportChangeLabel("USER")).toBe("내용 변경 감지");
  });

  it("두 줄을 넘거나 긴 본문만 펼친다", () => {
    expect(reportBodyNeedsToggle("안녕하세요.\n수정된 내용입니다.")).toBe(false);
    expect(reportBodyNeedsToggle("첫 줄\n둘째\n셋째")).toBe(true);
    expect(reportBodyNeedsToggle("가".repeat(81))).toBe(true);
  });
});
