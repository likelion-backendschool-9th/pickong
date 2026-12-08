import { accessRows, addBlock, blockRows, clientIp, isActive, type BlockRow } from "../lib/adminAccessStore.ts";
import { HttpError, type Ctx, type Route } from "../router.ts";
import { currentAdmin, mockAdmins, requireAdmin } from "./adminAuth.ts";

/** 관리자 접속 기록 · IP 차단 mock (#502). 백엔드와 같은 보기 범위 · 해제 규칙 */
const PATH = "/api/v1/admin";
const IPV4 = /^(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(\.(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)){3}$/;
const DURATION_MS: Record<string, number | null> = { "1H": 3_600_000, "1D": 86_400_000, "7D": 7 * 86_400_000, "30D": 30 * 86_400_000, PERMANENT: null };

const roleOf = (adminId: number | null) => mockAdmins.find((a) => Number(a.id) === adminId)?.role ?? null;

function blockView(block: BlockRow, actorRole: string) {
  const active = isActive(block);
  return { ...block, active, releasable: active && (actorRole === "SUPER_ADMIN" || block.blockedByRole === "OPERATOR") };
}

function reasonOf(value: unknown, required: boolean) {
  const reason = String(value ?? "").trim();
  if ((required && !reason) || Array.from(reason).length > 200) {
    throw new HttpError(400, "INVALID_ADMIN_REASON", "사유를 200자 안으로 적어 주세요.");
  }
  return reason || null;
}

const actorOf = (ctx: Ctx) => currentAdmin(ctx).admin;

export const adminAccessRoutes: Route[] = ([
  { method: "GET", path: PATH + "/access-logs", handler: (ctx) => {
    const actor = actorOf(ctx);
    const q = ctx.query;
    const page = Math.max(0, Number(q.get("page") ?? 0) || 0);
    const from = q.get("from") ? Date.parse(`${q.get("from")}T00:00:00+09:00`) : null;
    const to = q.get("to") ? Date.parse(`${q.get("to")}T00:00:00+09:00`) + 86_400_000 : null;
    const rows = accessRows.filter((row) => {
      const role = roleOf(row.adminId);
      const visible = actor.role === "SUPER_ADMIN" || row.adminId === null || row.adminId === Number(actor.id) || role === "STAFF";
      const at = Date.parse(row.createdAt);
      return visible && (!q.get("event") || row.event === q.get("event")) && (!q.get("ip") || row.ip === q.get("ip"))
        && (!q.get("username") || row.username === q.get("username"))
        && (!q.get("adminId") || row.adminId === Number(q.get("adminId")))
        && (from === null || at >= from) && (to === null || at < to);
    });
    return {
      items: rows.slice(page * 50, page * 50 + 50).map((row) => ({ ...row, adminRole: roleOf(row.adminId),
        ipBlocked: blockRows.some((block) => block.ip === row.ip && isActive(block)) })),
      hasNext: rows.length > (page + 1) * 50,
    };
  } },
  { method: "GET", path: PATH + "/ip-blocks", handler: (ctx) => {
    const actor = actorOf(ctx);
    const active = (ctx.query.get("status") ?? "ACTIVE") === "ACTIVE";
    const page = Math.max(0, Number(ctx.query.get("page") ?? 0) || 0);
    return blockRows.filter((block) => isActive(block) === active).slice(page * 50, page * 50 + 50)
      .map((block) => blockView(block, actor.role));
  } },
  { method: "POST", path: PATH + "/ip-blocks", handler: (ctx) => {
    const actor = actorOf(ctx);
    const ip = String(ctx.body?.ip ?? "").trim();
    if (!IPV4.test(ip) && !(ip.includes(":") && /^[0-9a-fA-F:.]{2,45}$/.test(ip))) {
      throw new HttpError(400, "INVALID_IP", "IP 주소를 확인해 주세요.");
    }
    const duration = String(ctx.body?.duration ?? "");
    if (!(duration in DURATION_MS)) throw new HttpError(400, "INVALID_INPUT", "기간을 확인해 주세요.");
    if (ip === clientIp(ctx.headers)) throw new HttpError(400, "CANNOT_BLOCK_OWN_IP", "지금 접속한 IP는 차단할 수 없어요.");
    const reason = reasonOf(ctx.body?.reason, true)!;
    if (blockRows.some((block) => block.ip === ip && isActive(block))) {
      throw new HttpError(409, "ADMIN_IP_ALREADY_BLOCKED", "이미 차단 중인 IP예요.");
    }
    const length = DURATION_MS[duration];
    const now = Date.now();
    const block = addBlock({ ip, reason, blockedBy: actor.username, blockedByRole: actor.role === "SUPER_ADMIN" ? "SUPER_ADMIN" : "OPERATOR",
      createdAt: new Date(now).toISOString(), expiresAt: length === null ? null : new Date(now + length).toISOString(),
      releasedAt: null, releasedBy: null, releaseReason: null });
    return blockView(block, actor.role);
  } },
  { method: "DELETE", path: PATH + "/ip-blocks/:id", handler: (ctx) => {
    const actor = actorOf(ctx);
    const block = blockRows.find((row) => String(row.id) === ctx.params.id);
    if (!block) throw new HttpError(404, "ADMIN_IP_BLOCK_NOT_FOUND", "차단 기록을 찾을 수 없어요.");
    if (actor.role !== "SUPER_ADMIN" && block.blockedByRole !== "OPERATOR") throw new HttpError(403, "FORBIDDEN", "권한이 없어요.");
    if (!isActive(block)) throw new HttpError(409, "ADMIN_IP_BLOCK_ENDED", "이미 해제된 차단이에요.");
    Object.assign(block, { releasedAt: new Date().toISOString(), releasedBy: actor.username, releaseReason: reasonOf(ctx.body?.reason, false) });
    return blockView(block, actor.role);
  } },
] satisfies Route[]).map(requireAdmin);
