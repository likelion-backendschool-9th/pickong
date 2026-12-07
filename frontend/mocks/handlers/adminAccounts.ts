import { canManage, type AdminRole } from "../lib/adminRoles.ts";
import { HttpError, type Ctx, type Route } from "../router.ts";
import { currentAdmin, endSessionsOf, mockAdmins, requireAdmin, type MockAdmin } from "./adminAuth.ts";

/** 관리자 · 스태프 계정 관리 mock (#502, common_blueprint 5.28). 백엔드와 같은 규칙으로 403 · 404 · 409를 냄 */
const PATH = "/api/v1/admin/accounts";
const USERNAME = /^[a-z][a-z0-9._-]{3,29}$/;

interface Log {
  id: number; createdAt: string; adminUsername: string; adminRole: string; actionType: string; targetType: string | null;
  targetId: number | null; targetName: string | null; reason: string | null; detail: string | null; sourceReportId: number | null;
}

let nextLogId = 100;
const logs: Log[] = [
  { id: 3, createdAt: "2026-12-05T02:10:00Z", adminUsername: "mock-staff", adminRole: "STAFF", actionType: "SANCTION_USER", targetType: "USER", targetId: 2, targetName: "@mock_user", reason: "욕설 댓글 반복", detail: "{\"type\":\"WARNING\"}", sourceReportId: 7 },
  { id: 2, createdAt: "2026-12-04T08:30:00Z", adminUsername: "mock-staff", adminRole: "STAFF", actionType: "HIDE_CONTENT", targetType: "COMMENT", targetId: 11, targetName: null, reason: "광고 댓글", detail: null, sourceReportId: null },
  { id: 1, createdAt: "2026-12-03T09:02:00Z", adminUsername: "mock-operator", adminRole: "OPERATOR", actionType: "HIDE_CONTENT", targetType: "FEED", targetId: 11, targetName: null, reason: "부적절한 사진", detail: null, sourceReportId: null },
];

const visible = (actor: MockAdmin, target: MockAdmin) =>
  actor.id === target.id || actor.role === "SUPER_ADMIN" || canManage(actor.role, target.role);

function view(actor: MockAdmin, target: MockAdmin) {
  const own = logs.filter((log) => log.adminUsername === target.username);
  const manageable = actor.id !== target.id && canManage(actor.role, target.role) && target.status !== "DELETED";
  return {
    id: target.id, username: target.username, role: target.role, status: target.status, statusReason: target.statusReason,
    statusChangedAt: target.statusChangedAt, createdBy: target.createdBy, lastLoginAt: target.lastLoginAt, createdAt: target.createdAt,
    actionCount: own.length, lastActionAt: own[0]?.createdAt ?? null,
    manageable, roleChangeable: manageable && actor.role === "SUPER_ADMIN", self: actor.id === target.id,
  };
}

function find(actor: MockAdmin, id: string) {
  const target = mockAdmins.find((a) => a.id === id);
  if (!target || !visible(actor, target)) throw new HttpError(404, "ADMIN_NOT_FOUND", "관리자 계정을 찾을 수 없어요.");
  return target;
}

function manageable(actor: MockAdmin, id: string) {
  const target = find(actor, id);
  if (actor.id === target.id || !canManage(actor.role, target.role)) throw new HttpError(403, "FORBIDDEN", "권한이 없어요.");
  return target;
}

function reasonOf(body: unknown) {
  const reason = String((body as { reason?: unknown } | undefined)?.reason ?? "").trim();
  if (!reason || Array.from(reason).length > 200) throw new HttpError(400, "INVALID_ADMIN_REASON", "사유를 200자 안으로 적어 주세요.");
  return reason;
}

function checkPassword(value: unknown) {
  const password = typeof value === "string" ? value : "";
  if (Array.from(password).length < 8 || Buffer.byteLength(password) > 72 || !/\p{L}/u.test(password) || !/\p{Nd}/u.test(password)) {
    throw new HttpError(400, "INVALID_ADMIN_PASSWORD", "비밀번호는 8자 이상, 72바이트 이하로 영문과 숫자를 함께 써 주세요.");
  }
  return password;
}

function roleOf(value: unknown): AdminRole {
  if (value === "SUPER_ADMIN" || value === "OPERATOR" || value === "STAFF") return value;
  throw new HttpError(400, "INVALID_INPUT", "역할을 확인해 주세요.");
}

function record(actor: MockAdmin, actionType: string, target: MockAdmin, reason: string | null, detail: string | null = null) {
  logs.unshift({ id: nextLogId++, createdAt: new Date().toISOString(), adminUsername: actor.username, adminRole: actor.role, actionType,
    targetType: "ADMIN", targetId: Number(target.id), targetName: target.username, reason, detail, sourceReportId: null });
}

const actorOf = (ctx: Ctx) => currentAdmin(ctx).admin;
const now = () => new Date().toISOString();

export const adminAccountRoutes: Route[] = ([
  { method: "GET", path: PATH, handler: (ctx) => {
    const actor = actorOf(ctx);
    const order: Record<AdminRole, number> = { SUPER_ADMIN: 0, OPERATOR: 1, STAFF: 2 };
    return mockAdmins.filter((a) => visible(actor, a))
      .sort((a, b) => order[a.role] - order[b.role] || a.username.localeCompare(b.username))
      .map((a) => view(actor, a));
  } },
  { method: "GET", path: PATH + "/:id", handler: (ctx) => view(actorOf(ctx), find(actorOf(ctx), ctx.params.id)) },
  { method: "GET", path: PATH + "/:id/actions", handler: (ctx) => {
    const target = find(actorOf(ctx), ctx.params.id);
    const page = Math.max(0, Number(ctx.query.get("page") ?? 0) || 0);
    const own = logs.filter((log) => log.adminUsername === target.username);
    return { items: own.slice(page * 50, page * 50 + 50), hasNext: own.length > (page + 1) * 50 };
  } },
  { method: "POST", path: PATH, handler: (ctx) => {
    const actor = actorOf(ctx);
    const role = roleOf(ctx.body?.role);
    const username = String(ctx.body?.username ?? "").trim();
    if (!USERNAME.test(username)) throw new HttpError(400, "INVALID_ADMIN_USERNAME", "아이디 형식을 확인해 주세요.");
    const password = checkPassword(ctx.body?.password);
    if (!canManage(actor.role, role)) throw new HttpError(403, "FORBIDDEN", "권한이 없어요.");
    if (mockAdmins.some((a) => a.username === username)) throw new HttpError(409, "ADMIN_USERNAME_TAKEN", "이미 사용 중인 아이디예요.");
    const created: MockAdmin = { id: String(Math.max(...mockAdmins.map((a) => Number(a.id))) + 1), username, password, role,
      status: "ACTIVE", statusReason: null, statusChangedAt: null, createdBy: actor.username, lastLoginAt: null, createdAt: now() };
    mockAdmins.push(created);
    record(actor, "CREATE_ADMIN_ACCOUNT", created, null, JSON.stringify({ role }));
    return view(actor, created);
  } },
  { method: "POST", path: PATH + "/:id/suspend", handler: (ctx) => {
    const actor = actorOf(ctx);
    const target = manageable(actor, ctx.params.id);
    const reason = reasonOf(ctx.body);
    if (target.status !== "ACTIVE") throw new HttpError(409, "ADMIN_STATUS_CONFLICT", "계정 상태가 바뀌었어요. 다시 확인해 주세요.");
    Object.assign(target, { status: "DISABLED", statusReason: reason, statusChangedAt: now() });
    record(actor, "SUSPEND_ADMIN_ACCOUNT", target, reason);
    return view(actor, target);
  } },
  { method: "POST", path: PATH + "/:id/restore", handler: (ctx) => {
    const actor = actorOf(ctx);
    const target = manageable(actor, ctx.params.id);
    if (target.status !== "DISABLED") throw new HttpError(409, "ADMIN_STATUS_CONFLICT", "계정 상태가 바뀌었어요. 다시 확인해 주세요.");
    Object.assign(target, { status: "ACTIVE", statusReason: null, statusChangedAt: now() });
    record(actor, "RESTORE_ADMIN_ACCOUNT", target, null);
    return view(actor, target);
  } },
  { method: "DELETE", path: PATH + "/:id", handler: (ctx) => {
    const actor = actorOf(ctx);
    const target = manageable(actor, ctx.params.id);
    const reason = reasonOf(ctx.body);
    if (target.status === "DELETED") throw new HttpError(409, "ADMIN_STATUS_CONFLICT", "계정 상태가 바뀌었어요. 다시 확인해 주세요.");
    Object.assign(target, { status: "DELETED", statusReason: reason, statusChangedAt: now() });
    record(actor, "DELETE_ADMIN_ACCOUNT", target, reason);
    return view(actor, target);
  } },
  { method: "PATCH", path: PATH + "/:id/role", handler: (ctx) => {
    const actor = actorOf(ctx);
    const role = roleOf(ctx.body?.role);
    if (actor.role !== "SUPER_ADMIN") throw new HttpError(403, "FORBIDDEN", "권한이 없어요.");
    const target = manageable(actor, ctx.params.id);
    if (!canManage(actor.role, role)) throw new HttpError(403, "FORBIDDEN", "권한이 없어요.");
    if (target.status === "DELETED") throw new HttpError(409, "ADMIN_STATUS_CONFLICT", "계정 상태가 바뀌었어요. 다시 확인해 주세요.");
    if (target.role !== role) {
      record(actor, "CHANGE_ADMIN_ROLE", target, null, JSON.stringify({ from: target.role, to: role }));
      target.role = role;
    }
    return view(actor, target);
  } },
  { method: "PUT", path: PATH + "/:id/password", handler: (ctx) => {
    const actor = actorOf(ctx);
    const password = checkPassword(ctx.body?.password);
    const target = manageable(actor, ctx.params.id);
    if (target.status === "DELETED") throw new HttpError(409, "ADMIN_STATUS_CONFLICT", "계정 상태가 바뀌었어요. 다시 확인해 주세요.");
    target.password = password;
    endSessionsOf(target.username);
    record(actor, "RESET_ADMIN_PASSWORD", target, null);
    return undefined;
  } },
] satisfies Route[]).map(requireAdmin);
