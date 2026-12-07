/**
 * 관리자 접속 기록 · IP 차단 mock 저장소 (#502, common_blueprint 5.28).
 * 로그인(adminAuth.ts)이 기록하고 확인하며, 화면용 API(adminAccess.ts)가 읽고 바꿉니다.
 */
export type AccessEvent = "LOGIN_SUCCESS" | "LOGIN_FAILURE" | "LOGOUT";
export type LoginFailure = "BAD_CREDENTIALS" | "INACTIVE_ACCOUNT" | "BLOCKED_IP" | "TOO_MANY_ATTEMPTS";

export interface AccessRow {
  id: number; createdAt: string; event: AccessEvent; failureReason: LoginFailure | null; adminId: number | null;
  username: string; ip: string; userAgent: string | null;
}

export interface BlockRow {
  id: number; ip: string; reason: string; blockedBy: string; blockedByRole: "SUPER_ADMIN" | "OPERATOR"; createdAt: string;
  expiresAt: string | null; releasedAt: string | null; releasedBy: string | null; releaseReason: string | null;
}

let nextAccessId = 10;
let nextBlockId = 3;
const UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";

export const accessRows: AccessRow[] = [
  { id: 4, createdAt: "2026-12-06T23:40:00Z", event: "LOGIN_FAILURE", failureReason: "BAD_CREDENTIALS", adminId: null, username: "admin", ip: "203.0.113.50", userAgent: "python-requests/2.32" },
  { id: 3, createdAt: "2026-12-06T23:39:30Z", event: "LOGIN_FAILURE", failureReason: "BAD_CREDENTIALS", adminId: null, username: "root", ip: "203.0.113.50", userAgent: "python-requests/2.32" },
  { id: 2, createdAt: "2026-12-06T09:00:00Z", event: "LOGIN_SUCCESS", failureReason: null, adminId: 3, username: "mock-staff", ip: "198.51.100.23", userAgent: UA },
  { id: 1, createdAt: "2026-12-06T08:30:00Z", event: "LOGIN_SUCCESS", failureReason: null, adminId: 2, username: "mock-operator", ip: "198.51.100.10", userAgent: UA },
];

export const blockRows: BlockRow[] = [
  { id: 2, ip: "203.0.113.99", reason: "관리자 로그인 무차별 대입", blockedBy: "mock-super-admin", blockedByRole: "SUPER_ADMIN",
    createdAt: "2026-12-05T01:00:00Z", expiresAt: null, releasedAt: null, releasedBy: null, releaseReason: null },
  { id: 1, ip: "198.51.100.77", reason: "퇴사자 사무실 IP", blockedBy: "mock-operator", blockedByRole: "OPERATOR",
    createdAt: "2026-12-01T01:00:00Z", expiresAt: "2026-12-02T01:00:00Z", releasedAt: null, releasedBy: null, releaseReason: null },
];

export const isActive = (block: BlockRow, now = Date.now()) =>
  block.releasedAt === null && (block.expiresAt === null || Date.parse(block.expiresAt) > now);

export const isBlocked = (ip: string) => blockRows.some((block) => block.ip === ip && isActive(block));

export function recordAccess(row: Omit<AccessRow, "id" | "createdAt">) {
  accessRows.unshift({ ...row, id: nextAccessId++, createdAt: new Date().toISOString(), userAgent: row.userAgent?.slice(0, 500) ?? null });
}

export function addBlock(row: Omit<BlockRow, "id">) {
  const block = { ...row, id: nextBlockId++ };
  blockRows.unshift(block);
  return block;
}

/** mock은 상대 주소를 모르므로 X-Forwarded-For 첫 값, 없으면 127.0.0.1 */
export function clientIp(headers: Record<string, string | string[] | undefined>) {
  const raw = headers["x-forwarded-for"];
  const first = (Array.isArray(raw) ? raw[0] : raw)?.split(",")[0]?.trim();
  return first || "127.0.0.1";
}
