/**
 * 관리자 역할별 접근 규칙 (#502). 백엔드 SecurityConfig · AdminPermission과 같은 표이며 common_blueprint 5.27이 기준입니다.
 * mock은 프론트 코드(src)를 불러오지 않으므로 표를 여기에 따로 둡니다.
 */
export type AdminRole = "SUPER_ADMIN" | "OPERATOR" | "STAFF";

const LEVEL: Record<AdminRole, number> = { SUPER_ADMIN: 3, OPERATOR: 2, STAFF: 1 };
const PREFIX = "/api/v1/admin";

/** 최고 관리자만 */
const SUPER_PATHS = ["/audit-logs", "/sales"];
/** 관리자 이상 (스태프 제외) */
const OPERATOR_PATHS = ["/stats", "/summary", "/system-status", "/api-usage", "/terms", "/creators", "/creator-grades",
  "/refunds", "/settlements", "/accounts", "/access-logs", "/ip-blocks", "/media"];

const under = (path: string, prefixes: string[]) =>
  prefixes.some((prefix) => path === PREFIX + prefix || path.startsWith(PREFIX + prefix + "/"));

/** 그 요청에 필요한 최소 역할. path는 라우트 패턴(:id 포함)이어도 됩니다 */
export function minimumRole(method: string, path: string, body?: unknown): AdminRole {
  if (under(path, SUPER_PATHS)) return "SUPER_ADMIN";
  const write = method !== "GET";
  if (write && (path === PREFIX + "/settlements/close" || path.startsWith(PREFIX + "/creator-grades"))) return "SUPER_ADMIN";
  if (under(path, OPERATOR_PATHS)) return "OPERATOR";
  // 지도 장소 쓰기
  if (write && under(path, ["/places"])) return "OPERATOR";
  // 영구 정지 · 제재 해제 (신고 처리의 영구 정지 포함)
  const sanctionType = (body as { type?: unknown; sanctionType?: unknown } | undefined);
  if (write && path.includes("/sanctions") && (method === "DELETE" || sanctionType?.type === "BAN")) return "OPERATOR";
  if (write && path.endsWith("/resolve") && sanctionType?.sanctionType === "BAN") return "OPERATOR";
  return "STAFF";
}

export function atLeast(role: AdminRole, minimum: AdminRole) {
  return LEVEL[role] >= LEVEL[minimum];
}

/** actor가 target 역할의 계정을 관리할 수 있는지: 관리자 이상이고 더 높은 등급. 최고 관리자는 대상이 아님 */
export function canManage(actor: AdminRole, target: AdminRole) {
  return atLeast(actor, "OPERATOR") && LEVEL[actor] > LEVEL[target] && target !== "SUPER_ADMIN";
}
