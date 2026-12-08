import { describe, expect, it } from "vitest";
import { can, canManage, canOpen, creatableRoles, pathPermission, roleLabel } from "./permissions";

describe("관리자 권한표 (#502)", () => {
  it("최고 관리자는 관리자 · 스태프를, 관리자는 스태프만 관리하고, 스태프는 아무도 관리하지 못한다", () => {
    expect(creatableRoles("SUPER_ADMIN")).toEqual(["OPERATOR", "STAFF"]);
    expect(creatableRoles("OPERATOR")).toEqual(["STAFF"]);
    expect(creatableRoles("STAFF")).toEqual([]);
    expect(canManage("OPERATOR", "OPERATOR")).toBe(false);
    expect(canManage("SUPER_ADMIN", "SUPER_ADMIN")).toBe(false);
  });

  it("스태프는 경고 · 기간 정지까지만, 영구 정지와 해제는 관리자 이상", () => {
    expect(can("STAFF", "SEVERE_SANCTION")).toBe(false);
    expect(can("OPERATOR", "SEVERE_SANCTION")).toBe(true);
  });

  it("정산 마감 · 매출 · 감사 기록 · 역할 변경은 최고 관리자만", () => {
    for (const permission of ["CLOSE_SETTLEMENTS", "VIEW_SALES", "VIEW_AUDIT_LOGS", "CHANGE_ADMIN_ROLES", "DEFINE_CREATOR_GRADES"] as const) {
      expect(can("SUPER_ADMIN", permission)).toBe(true);
      expect(can("OPERATOR", permission)).toBe(false);
    }
  });

  it("역할을 모르면 아무 권한도 없다 (옛 CS 포함)", () => {
    expect(can(undefined, "VIEW_ANALYTICS")).toBe(false);
    expect(can("CS", "VIEW_ANALYTICS")).toBe(false);
    expect(canOpen(undefined, "/admin/users")).toBe(false);
    expect(roleLabel("CS")).toBe("CS");
    expect(roleLabel("STAFF")).toBe("스태프");
  });

  it("메뉴 경로는 하위 경로까지 같은 권한이 필요하고, 표에 없는 경로는 스태프도 연다", () => {
    expect(pathPermission("/admin/accounts/12")).toBe("MANAGE_ADMIN_ACCOUNTS");
    expect(pathPermission("/admin/analytics/inflow")).toBe("VIEW_ANALYTICS");
    expect(pathPermission("/admin/users/suspended")).toBeNull();
    expect(canOpen("STAFF", "/admin/users/3")).toBe(true);
    expect(canOpen("STAFF", "/admin/reports")).toBe(true);
    expect(canOpen("STAFF", "/admin/places")).toBe(true);
    expect(canOpen("STAFF", "/admin/places/new")).toBe(false);
    expect(canOpen("STAFF", "/admin/creators")).toBe(false);
    expect(canOpen("OPERATOR", "/admin/accounts")).toBe(true);
    expect(canOpen("OPERATOR", "/admin/sales")).toBe(false);
    expect(canOpen("SUPER_ADMIN", "/admin/audit-logs")).toBe(true);
    expect(canOpen("OPERATOR", "/admin/access-logs")).toBe(true);
    expect(canOpen("OPERATOR", "/admin/ip-blocks")).toBe(true);
    expect(canOpen("STAFF", "/admin/access-logs")).toBe(false);
    expect(canOpen("STAFF", "/admin/ip-blocks")).toBe(false);
  });
});
