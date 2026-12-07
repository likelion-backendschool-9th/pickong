import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it, vi } from "vitest";
import { AdminNav, visibleGroups } from "./AdminShell";

vi.mock("next/navigation", () => ({ usePathname: () => "/admin" }));

const labels = (role?: "SUPER_ADMIN" | "OPERATOR" | "STAFF") =>
  visibleGroups(role).flatMap((group) => group.items.map((item) => item.label));

describe("역할별 관리자 메뉴 (#502)", () => {
  it("스태프는 회원 · 콘텐츠 · 장소 메뉴만 보고 분석 · 크리에이터 · 시스템 묶음은 통째로 빠진다", () => {
    const staff = labels("STAFF");
    expect(staff).toEqual(expect.arrayContaining(["대시보드", "회원 관리", "정지 회원", "신고 처리", "제보 관리", "지도 관리"]));
    expect(staff).not.toContain("탈퇴 분석");
    expect(staff).not.toContain("크리에이터 심사");
    expect(staff).not.toContain("관리자 계정");
    expect(staff).not.toContain("접속 기록");
    expect(staff).not.toContain("IP 차단");
    expect(visibleGroups("STAFF").map((group) => group.title)).not.toContain("분석");
  });

  it("관리자는 매출 · 감사 기록만 못 보고, 최고 관리자는 모두 본다", () => {
    const operator = labels("OPERATOR");
    expect(operator).toContain("관리자 계정");
    expect(operator).toEqual(expect.arrayContaining(["접속 기록", "IP 차단"]));
    expect(operator).toContain("환불 처리");
    expect(operator).not.toContain("매출 현황");
    expect(operator).not.toContain("감사 기록");
    expect(labels("SUPER_ADMIN")).toEqual(labels());
  });

  it("메뉴 링크도 역할에 맞게 그린다", () => {
    const html = renderToStaticMarkup(createElement(AdminNav, { pathname: "/admin", role: "STAFF" }));
    expect(html).toContain("회원 관리");
    expect(html).not.toContain("감사 기록");
  });
});
