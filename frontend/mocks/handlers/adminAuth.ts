import { randomUUID } from "node:crypto";
import { clientIp, isBlocked, recordAccess, type LoginFailure } from "../lib/adminAccessStore.ts";
import { atLeast, minimumRole, type AdminRole } from "../lib/adminRoles.ts";
import { HttpError, withCookies, type Ctx, type Route } from "../router.ts";

const SESSION = "pickong_admin_sid";
const CSRF = "XSRF-TOKEN";
const PATH = "/api/v1/admin";
const IDLE_SECONDS = 900;
export const MOCK_ADMIN_PASSWORD = "mock-admin";

/** 관리자 계정 (#502). 계정 관리 mock(adminAccounts.ts)이 같은 목록을 바꿉니다 */
export interface MockAdmin {
  id: string;
  username: string;
  password: string;
  role: AdminRole;
  status: "ACTIVE" | "DISABLED" | "DELETED";
  statusReason: string | null;
  statusChangedAt: string | null;
  createdBy: string | null;
  lastLoginAt: string | null;
  createdAt: string;
}

const seed = (id: string, username: string, role: AdminRole): MockAdmin => ({
  id, username, password: MOCK_ADMIN_PASSWORD, role, status: "ACTIVE", statusReason: null, statusChangedAt: null,
  createdBy: null, lastLoginAt: null, createdAt: "2026-11-01T00:00:00Z",
});
export const mockAdmins: MockAdmin[] = [
  seed("1", "mock-super-admin", "SUPER_ADMIN"),
  seed("2", "mock-operator", "OPERATOR"),
  seed("3", "mock-staff", "STAFF"),
];

const sessions = new Map<string, { accountId: string; sessionKey: string; expires: number }>();

type AdminRequest = Pick<Ctx, "cookies" | "headers">;

function csrf(ctx: AdminRequest, code = "FORBIDDEN") {
  const token = ctx.cookies[CSRF];
  if (!token || token !== ctx.headers["x-xsrf-token"]) {
    throw new HttpError(403, code, "CSRF 토큰을 확인해 주세요.");
  }
}

/** 그 관리자의 모든 세션을 끊음. 비밀번호 초기화 때 백엔드처럼 다음 요청부터 401 */
export function endSessionsOf(username: string) {
  for (const [id, session] of sessions) if (session.accountId === username) sessions.delete(id);
}

/** 지금 세션의 관리자. 정지 · 삭제되면 백엔드처럼 세션을 끊고 401 */
export function currentAdmin(ctx: AdminRequest) {
  const now = Date.now();
  for (const [id, session] of sessions) if (session.expires <= now) sessions.delete(id);
  const sid = ctx.cookies[SESSION];
  const session = sessions.get(sid);
  const admin = session && mockAdmins.find((a) => a.username === session.accountId && a.status === "ACTIVE");
  if (!session || !admin) {
    sessions.delete(sid);
    throw new HttpError(401, "UNAUTHORIZED", "관리자 로그인이 필요해요.");
  }
  session.expires = now + IDLE_SECONDS * 1000;
  return { accountId: admin.username, admin, role: admin.role, sessionKey: session.sessionKey };
}

function requireRole(role: AdminRole, minimum: AdminRole) {
  if (!atLeast(role, minimum)) throw new HttpError(403, "FORBIDDEN", "권한이 없어요.");
}

/** 장소 사진 업로드처럼 라우터 밖의 쓰기. 관리자 이상 + CSRF */
export function requireAdminWrite(ctx: AdminRequest, minimum: AdminRole = "OPERATOR") {
  const session = currentAdmin(ctx);
  csrf(ctx);
  requireRole(session.role, minimum);
  return session;
}

/** 최고 관리자만 쓰는 mock 경로 (감사 기록 내보내기 등) */
export function requireSuperAdmin(ctx: AdminRequest, write = false) {
  const session = currentAdmin(ctx);
  if (write) csrf(ctx, "INVALID_CSRF_TOKEN");
  if (session.role !== "SUPER_ADMIN") throw new HttpError(403, "FORBIDDEN", "최고 관리자 권한이 필요해요.");
  return session;
}

/** 관리자 라우트 공통: 차단 IP, 로그인, 쓰기는 CSRF, 역할별 경로 규칙(lib/adminRoles.ts) */
export function requireAdmin(route: Route): Route {
  return { ...route, handler: (ctx) => {
    if (isBlocked(clientIp(ctx.headers))) throw new HttpError(403, "ADMIN_IP_BLOCKED", "이 IP에서는 관리자 화면을 쓸 수 없어요.");
    const session = currentAdmin(ctx);
    if (route.method !== "GET") csrf(ctx);
    requireRole(session.role, minimumRole(route.method, route.path, ctx.body));
    return route.handler({ ...ctx, adminAccountId: session.accountId });
  } };
}

const view = (admin: MockAdmin, sessionKey: string) => ({ id: admin.id, username: admin.username, role: admin.role, sessionKey });

export const adminAuthRoutes: Route[] = [
  { method: "GET", path: PATH + "/auth/csrf", handler: (ctx) =>
    withCookies(undefined, [CSRF + "=" + (ctx.cookies[CSRF] ?? randomUUID()) + "; Path=/; SameSite=Lax"]) },
  { method: "POST", path: PATH + "/auth/login", handler: (ctx) => {
    csrf(ctx);
    const username = String(ctx.body?.username ?? "").trim().slice(0, 50);
    const admin = mockAdmins.find((a) => a.username === username);
    const ip = clientIp(ctx.headers);
    const userAgent = typeof ctx.headers["user-agent"] === "string" ? ctx.headers["user-agent"] : null;
    const fail = (failureReason: LoginFailure) => recordAccess({ event: "LOGIN_FAILURE", failureReason,
      adminId: admin ? Number(admin.id) : null, username, ip, userAgent });
    if (isBlocked(ip)) {
      fail("BLOCKED_IP");
      throw new HttpError(403, "ADMIN_IP_BLOCKED", "이 IP에서는 관리자 화면을 쓸 수 없어요.");
    }
    if (!admin || admin.status !== "ACTIVE" || ctx.body?.password !== admin.password) {
      fail(admin && ctx.body?.password === admin.password ? "INACTIVE_ACCOUNT" : "BAD_CREDENTIALS");
      throw new HttpError(401, "UNAUTHORIZED", "관리자 아이디 또는 비밀번호를 확인해 주세요.");
    }
    recordAccess({ event: "LOGIN_SUCCESS", failureReason: null, adminId: Number(admin.id), username, ip, userAgent });
    sessions.delete(ctx.cookies[SESSION]);
    const id = randomUUID();
    const sessionKey = randomUUID();
    sessions.set(id, { accountId: admin.username, sessionKey, expires: Date.now() + IDLE_SECONDS * 1000 });
    admin.lastLoginAt = new Date().toISOString();
    return withCookies(view(admin, sessionKey), [SESSION + "=" + id + "; Path=" + PATH + "; HttpOnly; SameSite=Lax"]);
  } },
  { method: "GET", path: PATH + "/auth/me", handler: (ctx) => {
    const { admin, sessionKey } = currentAdmin(ctx);
    return view(admin, sessionKey);
  } },
  { method: "POST", path: PATH + "/auth/logout", handler: (ctx) => {
    const { admin } = currentAdmin(ctx);
    csrf(ctx);
    recordAccess({ event: "LOGOUT", failureReason: null, adminId: Number(admin.id), username: admin.username,
      ip: clientIp(ctx.headers), userAgent: typeof ctx.headers["user-agent"] === "string" ? ctx.headers["user-agent"] : null });
    sessions.delete(ctx.cookies[SESSION]);
    return withCookies(undefined, [SESSION + "=; Path=" + PATH + "; Max-Age=0; HttpOnly; SameSite=Lax"]);
  } },
];
