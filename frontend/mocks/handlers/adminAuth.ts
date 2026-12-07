import { randomUUID } from "node:crypto";
import { HttpError, withCookies, type Ctx, type Route } from "../router.ts";

const SESSION = "pickong_admin_sid";
const CSRF = "XSRF-TOKEN";
const PATH = "/api/v1/admin";
const IDLE_SECONDS = 900;
type Role = "SUPER_ADMIN" | "OPERATOR" | "CS";
const roles = new Map<string, Role>([
  ["mock-super-admin", "SUPER_ADMIN"],
  ["mock-operator", "OPERATOR"],
  ["mock-cs", "CS"],
]);
const sessions = new Map<string, { accountId: string; role: Role; sessionKey: string; expires: number }>();

type AdminRequest = Pick<Ctx, "cookies" | "headers">;

function csrf(ctx: AdminRequest, code = "FORBIDDEN") {
  const token = ctx.cookies[CSRF];
  if (!token || token !== ctx.headers["x-xsrf-token"]) {
    throw new HttpError(403, code, "CSRF 토큰을 확인해 주세요.");
  }
}

function current(ctx: AdminRequest) {
  const now = Date.now();
  for (const [id, session] of sessions) if (session.expires <= now) sessions.delete(id);
  const session = sessions.get(ctx.cookies[SESSION]);
  if (!session) throw new HttpError(401, "UNAUTHORIZED", "관리자 로그인이 필요해요.");
  session.expires = now + IDLE_SECONDS * 1000;
  return session;
}

export function requireAdminWrite(ctx: AdminRequest) {
  const session = current(ctx);
  csrf(ctx);
  if (session.role === "CS") throw new HttpError(403, "FORBIDDEN", "조회 전용 관리자입니다.");
  return session;
}

export function requireSuperAdmin(ctx: AdminRequest, write = false) {
  const session = current(ctx);
  if (write) csrf(ctx, "INVALID_CSRF_TOKEN");
  if (session.role !== "SUPER_ADMIN") throw new HttpError(403, "FORBIDDEN", "최고 관리자 권한이 필요해요.");
  return session;
}

export function requireAdmin(route: Route): Route {
  return { ...route, handler: (ctx) => {
    const session = route.method === "GET" ? current(ctx) : requireAdminWrite(ctx);
    return route.handler({ ...ctx, adminAccountId: session.accountId });
  } };
}

export const adminAuthRoutes: Route[] = [
  { method: "GET", path: PATH + "/auth/csrf", handler: (ctx) =>
    withCookies(undefined, [CSRF + "=" + (ctx.cookies[CSRF] ?? randomUUID()) + "; Path=/; SameSite=Lax"]) },
  { method: "POST", path: PATH + "/auth/login", handler: (ctx) => {
    csrf(ctx);
    const accountId = ctx.body?.username;
    const role = roles.get(accountId);
    if (!role || ctx.body?.password !== "mock-admin") {
      throw new HttpError(401, "UNAUTHORIZED", "관리자 아이디 또는 비밀번호를 확인해 주세요.");
    }
    sessions.delete(ctx.cookies[SESSION]);
    const id = randomUUID();
    const sessionKey = randomUUID();
    sessions.set(id, { accountId, role, sessionKey, expires: Date.now() + IDLE_SECONDS * 1000 });
    return withCookies({ role, sessionKey }, [SESSION + "=" + id + "; Path=" + PATH + "; HttpOnly; SameSite=Lax"]);
  } },
  { method: "GET", path: PATH + "/auth/me", handler: (ctx) => {
    const { role, sessionKey } = current(ctx);
    return { role, sessionKey };
  } },
  { method: "POST", path: PATH + "/auth/logout", handler: (ctx) => {
    current(ctx);
    csrf(ctx);
    sessions.delete(ctx.cookies[SESSION]);
    return withCookies(undefined, [SESSION + "=; Path=" + PATH + "; Max-Age=0; HttpOnly; SameSite=Lax"]);
  } },
];
