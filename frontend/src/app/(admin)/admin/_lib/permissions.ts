import { routes } from "@/shared/config/routes";

/**
 * 관리자 역할과 기능별 권한 (#502). 백엔드 `AdminPermission`과 같은 표이고 common_blueprint 5.28이 기준입니다.
 * 화면은 이 표로 메뉴 · 버튼을 숨기고, 실제 인가는 서버가 다시 합니다.
 */
export type AdminRole = "SUPER_ADMIN" | "OPERATOR" | "STAFF";

export const ADMIN_ROLES: AdminRole[] = ["SUPER_ADMIN", "OPERATOR", "STAFF"];

export const ROLE_LABEL: Record<AdminRole, string> = { SUPER_ADMIN: "최고 관리자", OPERATOR: "관리자", STAFF: "스태프" };

const LEVEL: Record<AdminRole, number> = { SUPER_ADMIN: 3, OPERATOR: 2, STAFF: 1 };

/** 기능별 최소 역할 */
const MINIMUM = {
  /** 회원 영구 정지, 제재 해제 (경고 · 기간 정지는 스태프도) */
  SEVERE_SANCTION: "OPERATOR",
  WRITE_PLACES: "OPERATOR",
  /** 대시보드 통계와 분석 메뉴 */
  VIEW_ANALYTICS: "OPERATOR",
  REVIEW_CREATORS: "OPERATOR",
  DEFINE_CREATOR_GRADES: "SUPER_ADMIN",
  MANAGE_REFUNDS: "OPERATOR",
  MANAGE_COLLECTION_SALES: "OPERATOR",
  VIEW_SALES: "SUPER_ADMIN",
  CLOSE_SETTLEMENTS: "SUPER_ADMIN",
  /** 운영 상태 · 유료 API 사용량 조회 */
  VIEW_SYSTEM_STATUS: "OPERATOR",
  /** 유료 API 월 한도 · 차단 설정 변경 */
  MANAGE_API_LIMITS: "SUPER_ADMIN",
  VIEW_TERMS: "OPERATOR",
  VIEW_AUDIT_LOGS: "SUPER_ADMIN",
  MANAGE_ADMIN_ACCOUNTS: "OPERATOR",
  /** 관리자 접속 기록(IP). 관리자는 본인 · 스태프 · 없는 아이디 기록만 */
  VIEW_ACCESS_LOGS: "OPERATOR",
  /** 관리자 화면 IP 차단 · 해제. 관리자는 관리자가 막은 것만 풂 */
  MANAGE_IP_BLOCKS: "OPERATOR",
  CHANGE_ADMIN_ROLES: "SUPER_ADMIN",
} as const satisfies Record<string, AdminRole>;

export type AdminPermission = keyof typeof MINIMUM;

/** 역할을 모르면(세션 없음 · 알 수 없는 값) 권한이 없는 것으로 봅니다 */
export function can(role: string | null | undefined, permission: AdminPermission): boolean {
  return isAdminRole(role) && LEVEL[role] >= LEVEL[MINIMUM[permission]];
}

/** actor가 target 역할의 계정을 만들거나 관리할 수 있는지: 더 높은 등급만. 최고 관리자는 대상이 될 수 없음 */
export function canManage(actor: string | null | undefined, target: AdminRole): boolean {
  return can(actor, "MANAGE_ADMIN_ACCOUNTS") && isAdminRole(actor) && LEVEL[actor] > LEVEL[target] && target !== "SUPER_ADMIN";
}

/** actor가 만들 수 있는 역할 (높은 순) */
export function creatableRoles(actor: string | null | undefined): AdminRole[] {
  return ADMIN_ROLES.filter((role) => canManage(actor, role));
}

export function isAdminRole(value: unknown): value is AdminRole {
  return typeof value === "string" && value in LEVEL;
}

/** 모르는 역할 값은 그대로 보여 줌 */
export function roleLabel(role: string) {
  return isAdminRole(role) ? ROLE_LABEL[role] : role;
}

/** 메뉴 경로별로 필요한 권한. 여기에 없으면 모든 관리자(스태프 포함)가 씁니다 */
const MENU: [string, AdminPermission][] = [
  [routes.adminWithdrawals(), "VIEW_ANALYTICS"],
  [routes.adminInflow(), "VIEW_ANALYTICS"],
  [routes.adminActivity(), "VIEW_ANALYTICS"],
  [routes.adminPerformance(), "VIEW_ANALYTICS"],
  [routes.adminVoc(), "VIEW_ANALYTICS"],
  [routes.adminCreators(), "REVIEW_CREATORS"],
  [routes.adminSales(), "VIEW_SALES"],
  [routes.adminRefunds(), "MANAGE_REFUNDS"],
  [routes.adminSettlements(), "MANAGE_REFUNDS"],
  [routes.adminAuditLogs(), "VIEW_AUDIT_LOGS"],
  [routes.adminAccounts(), "MANAGE_ADMIN_ACCOUNTS"],
  [routes.adminAccessLogs(), "VIEW_ACCESS_LOGS"],
  [routes.adminIpBlocks(), "MANAGE_IP_BLOCKS"],
  [routes.adminNotices(), "VIEW_TERMS"],
  [routes.adminStatus(), "VIEW_SYSTEM_STATUS"],
  [routes.adminNewPlace(), "WRITE_PLACES"],
];

/** 그 경로(하위 경로 포함)를 여는 데 필요한 권한. 없으면 null */
export function pathPermission(pathname: string): AdminPermission | null {
  return MENU.find(([href]) => pathname === href || pathname.startsWith(`${href}/`))?.[1] ?? null;
}

export function canOpen(role: string | null | undefined, pathname: string): boolean {
  const permission = pathPermission(pathname);
  return permission === null ? isAdminRole(role) : can(role, permission);
}
