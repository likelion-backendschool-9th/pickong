import { describe, expect, it } from "vitest";
import { normalizeReason, reasonError } from "./reason.ts";

describe("관리자 사유 검사 (mock)", () => {
  it("양끝의 Unicode 공백(NBSP · 전각 공백 포함)을 지운다", () => {
    expect(normalizeReason("\u3000\u00a0 사유 \u2003")).toBe("사유");
  });

  it("필수인데 공백뿐이면 오류, 필수가 아니면 통과", () => {
    expect(reasonError(" \u3000 ", true)).toBe("처리 사유를 입력해 주세요.");
    expect(reasonError(" ", false)).toBeNull();
  });

  it("코드 포인트 200자까지 허용한다 (이모지 1개 = 1자)", () => {
    expect(reasonError("😀".repeat(200), true)).toBeNull();
    expect(reasonError("😀".repeat(201), true)).toBe("사유는 200자까지 입력할 수 있어요.");
  });
});
