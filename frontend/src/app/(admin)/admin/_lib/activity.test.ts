import { describe, expect, it } from "vitest";
import { activityTarget } from "./activity";

const feedId = "0b6f3c1e-2a4d-4c8e-9f10-1234567890ab";

describe("최근 활동 링크 (#578)", () => {
  it("게시물 · 댓글은 회원 게시물이 아니라 관리자 게시물 상세로 간다", () => {
    expect(activityTarget({ type: "FEED", username: "seoyeon", feedId })).toBe(`/admin/contents/${feedId}`);
    expect(activityTarget({ type: "COMMENT", username: "minjun", feedId })).toBe(`/admin/contents/${feedId}`);
  });

  it("가입은 회원 프로필이 아니라 관리자 회원 목록에서 그 아이디로 검색한다", () => {
    expect(activityTarget({ type: "SIGNUP", username: "new.user_1", feedId: null })).toBe("/admin/users?q=new.user_1");
  });

  it("신고는 신고 목록으로 간다", () => {
    expect(activityTarget({ type: "REPORT", username: "reporter", feedId: null })).toBe("/admin/reports");
  });
});
