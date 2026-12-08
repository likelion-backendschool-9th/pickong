import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterEach, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { HttpError, RawResponse, type Ctx, type Route } from "../router.ts";
import { createRouter } from "../router.ts";
import { adminRoutes } from "./admin.ts";
import { adminAuthRoutes, requireAdmin } from "./adminAuth.ts";
import { creatorRoutes, creatorState } from "./creator.ts";

const baseline = structuredClone(creatorState.applications);
const creators = new Map(db.users.map((user) => [user.id, !!user.isCreator]));

function reset() {
  creatorState.applications.splice(0, creatorState.applications.length, ...structuredClone(baseline));
  for (const key of Object.keys(creatorState.qualifications)) delete creatorState.qualifications[key];
  for (const user of db.users) user.isCreator = creators.get(user.id) ?? false;
  // 신청에는 정산 계좌가 필요함
  creatorState.accounts[ME_ID] = { bank: "국민은행", accountNumber: "123456789012", holder: "예시", updatedAt: "2026-11-01T00:00:00.000Z" };
}

const reviewPaths = new Set([
  "/api/v1/admin/creators/apply/count",
  "/api/v1/admin/creators/apply",
  "/api/v1/admin/creators/apply/:applicationId",
]);

function cookieOf(response: RawResponse) {
  const header = response.headers["Set-Cookie"];
  return (typeof header === "string" ? header : header[0]).split(";")[0].split("=")[1];
}

function login(username: string) {
  const ctx: Ctx = { params: {}, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} };
  const csrf = cookieOf(adminAuthRoutes.find((route) => route.path.endsWith("/csrf"))!.handler(ctx) as RawResponse);
  const signedIn = adminAuthRoutes.find((route) => route.path.endsWith("/login"))!.handler({
    ...ctx,
    cookies: { "XSRF-TOKEN": csrf },
    headers: { "x-xsrf-token": csrf },
    body: { username, password: "mock-admin" },
  }) as RawResponse;
  return { cookie: `pickong_admin_sid=${cookieOf(signedIn)}; XSRF-TOKEN=${csrf}`, csrf };
}

async function listen(routes: Route[]) {
  const server = createServer(createRouter(routes.map((route) => ({ ...route, delay: 0 }))));
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", () => resolve()));
  const { port } = server.address() as AddressInfo;
  return { server, base: `http://127.0.0.1:${port}` };
}

async function call(base: string, method: string, path: string, session?: { cookie: string; csrf: string }, body?: unknown) {
  const response = await fetch(base + path, {
    method,
    headers: {
      ...(session ? { cookie: session.cookie, "x-xsrf-token": session.csrf } : {}),
      ...(body !== undefined ? { "content-type": "application/json" } : {}),
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await response.text();
  return { status: response.status, json: text ? JSON.parse(text) : undefined };
}

describe("크리에이터 Mock 계약", () => {
  let server: Server;
  let base: string;
  const operator = () => login("mock-operator");

  afterEach(async () => {
    reset();
    const current = server;
    server = undefined as unknown as Server;
    if (!current?.listening) return;
    await new Promise<void>((resolve, reject) => current.close((error) => (error ? reject(error) : resolve())));
  });

  async function up() {
    const started = await listen([
      ...adminAuthRoutes,
      ...adminRoutes.filter((route) => reviewPaths.has(route.path)),
      ...creatorRoutes.filter((route) => route.path.startsWith("/api/v1/me/creator") || route.path === "/api/v1/creators/apply"),
    ]);
    server = started.server;
    base = started.base;
  }

  it("status를 생략하면 PENDING이고 잘못된 status는 400이다", async () => {
    await up();
    const session = operator();
    const pending = await call(base, "GET", "/api/v1/admin/creators/apply", session);
    const reviewed = await call(base, "GET", "/api/v1/admin/creators/apply?status=REVIEWED", session);
    const count = await call(base, "GET", "/api/v1/admin/creators/apply/count", session);
    expect(pending.status).toBe(200);
    expect(pending.json.every((row: { status: string }) => row.status === "PENDING")).toBe(true);
    expect(count.json.pendingCreatorApplications).toBe(pending.json.length);
    expect(reviewed.json.every((row: { status: string }) => row.status !== "PENDING")).toBe(true);
    expect(pending.json[0]).not.toHaveProperty("userId");
    expect(pending.json[0].applicant).not.toHaveProperty("id");
    expect((await call(base, "GET", "/api/v1/admin/creators/apply?status=", session)).status).toBe(400);
    expect((await call(base, "GET", "/api/v1/admin/creators/apply?status=PENDING&status=REVIEWED", session)).status).toBe(400);
    expect((await call(base, "GET", "/api/v1/admin/creator-applications", session)).status).toBe(404);
  });

  it("승인·반려와 역할·reviewable·사유 길이를 지킨다", async () => {
    await up();
    const session = operator();
    const pending = await call(base, "GET", "/api/v1/admin/creators/apply", session);
    const target = pending.json.find((row: { reviewable: boolean }) => row.reviewable);
    expect((await call(base, "PATCH", `/api/v1/admin/creators/apply/${target.id}`, session, { approve: true })).status).toBe(200);
    expect((await call(base, "GET", "/api/v1/admin/creators/apply/count", session)).json.pendingCreatorApplications).toBe(pending.json.length - 1);
    expect((await call(base, "PATCH", `/api/v1/admin/creators/apply/${target.id}`, session, { approve: false, rejectReason: "다시" })).json.code).toBe("ALREADY_REVIEWED");
    expect((await call(base, "PATCH", "/api/v1/admin/creators/apply/not-a-uuid", session, { approve: true })).status).toBe(400);
    expect((await call(base, "PATCH", "/api/v1/admin/creators/apply/00000000-0000-4000-8000-000000000000", session, { approve: true })).status).toBe(404);
    const other = pending.json.find((row: { id: string }) => row.id !== target.id);
    expect((await call(base, "PATCH", `/api/v1/admin/creators/apply/${other.id}`, session, { approve: "true" })).status).toBe(400);
    expect((await call(base, "PATCH", `/api/v1/admin/creators/apply/${other.id}`, session, { approve: true, rejectReason: "" })).status).toBe(400);
    const superAdmin = login("mock-super-admin");
    expect((await call(base, "PATCH", `/api/v1/admin/creators/apply/${other.id}`, superAdmin, { approve: false, rejectReason: " " })).status).toBe(400);
    expect((await call(base, "PATCH", `/api/v1/admin/creators/apply/${other.id}`, superAdmin, { approve: false, rejectReason: "가".repeat(201) })).status).toBe(400);
    expect((await call(base, "PATCH", `/api/v1/admin/creators/apply/${other.id}`, superAdmin, { approve: true, rejectReason: null })).status).toBe(200);
    creatorState.applications.push({
      id: "c0ffee00-0000-4000-8000-000000000001", userId: "u-yujin", category: "TRAVEL", channelUrl: null,
      intro: "반려 사유 길이 확인용 신청입니다.", plan: "근교", status: "PENDING", submittedAt: new Date().toISOString(), reviewedAt: null, rejectReason: null,
    });
    const cs = login("mock-staff");
    expect((await call(base, "PATCH", "/api/v1/admin/creators/apply/c0ffee00-0000-4000-8000-000000000001", cs, { approve: false, rejectReason: "불가" })).status).toBe(403);
    expect((await call(base, "PATCH", "/api/v1/admin/creators/apply/c0ffee00-0000-4000-8000-000000000001", superAdmin, { approve: false, rejectReason: "가".repeat(200) })).status).toBe(200);
    creatorState.applications.push({
      id: "b7e1c2d3-4f56-4789-a012-3456789abcde", userId: "u-jimin", category: "CAFE", channelUrl: null,
      intro: "이미 크리에이터인 회원의 대기 신청입니다.", plan: "추가", status: "PENDING", submittedAt: new Date().toISOString(), reviewedAt: null, rejectReason: null,
    });
    const blocked = await call(base, "PATCH", "/api/v1/admin/creators/apply/b7e1c2d3-4f56-4789-a012-3456789abcde", superAdmin, { approve: true });
    expect(blocked.json.code).toBe("CREATOR_APPLICATION_NOT_REVIEWABLE");
  });

  it("회원 신청과 관리자 심사가 같은 신청 이력을 본다", async () => {
    await up();
    delete creatorState.accounts[ME_ID];
    const blocked = await call(base, "POST", "/api/v1/creators/apply", undefined, { category: "CAFE", intro: "계좌 없이 신청해 봅니다.", plan: "안 됨", channelUrl: null });
    expect(blocked.json.code).toBe("PAYOUT_ACCOUNT_REQUIRED");
    creatorState.accounts[ME_ID] = { bank: "국민은행", accountNumber: "123456789012", holder: "예시", updatedAt: "2026-11-01T00:00:00.000Z" };
    const created = await call(base, "POST", "/api/v1/creators/apply", undefined, {
      category: "CAFE", intro: "  성수 카페를 오래 기록했습니다.  ", plan: "숨은 카페", channelUrl: "",
    });
    expect(created.status).toBe(201);
    expect(created.json.id).toMatch(/^[0-9a-f-]{36}$/i);
    expect(created.json.channelUrl).toBeNull();
    expect(created.json).not.toHaveProperty("userId");
    expect((await call(base, "POST", "/api/v1/creators/apply", undefined, created.json)).status).toBe(409);
    const session = operator();
    const listed = await call(base, "GET", "/api/v1/admin/creators/apply", session);
    expect(listed.json.some((row: { id: string }) => row.id === created.json.id)).toBe(true);
    const stored = structuredClone(creatorState.applications.find((row) => row.id === created.json.id));
    const qualification = creatorState.qualifications[ME_ID];
    const isCreator = db.users.find((user) => user.id === ME_ID)?.isCreator;
    delete creatorState.accounts[ME_ID];
    const failed = await call(base, "PATCH", "/api/v1/admin/creators/apply/" + created.json.id, session, { approve: true });
    expect(failed).toMatchObject({ status: 409, json: { code: "PAYOUT_ACCOUNT_REQUIRED" } });
    expect(creatorState.applications.find((row) => row.id === created.json.id)).toEqual(stored);
    expect(creatorState.qualifications[ME_ID]).toBe(qualification);
    expect(db.users.find((user) => user.id === ME_ID)?.isCreator).toBe(isCreator);
    expect((await call(base, "GET", "/api/v1/me/creator")).json.application.status).toBe("PENDING");
    const rejected = await call(base, "PATCH", `/api/v1/admin/creators/apply/${created.json.id}`, session, { approve: false, rejectReason: "계획을 보완해 주세요." });
    expect(rejected.status).toBe(200);
    const overview = await call(base, "GET", "/api/v1/me/creator");
    expect(overview.json.status).toBe("REJECTED");
    expect(overview.json.feeRate).toBeNull();
    expect(overview.json.application.rejectReason).toBe("계획을 보완해 주세요.");
    const saved = await call(base, "PUT", "/api/v1/me/creator/payout-account", undefined,
      { bank: "국민은행", accountNumber: "123456789012", holder: "예시" });
    expect(saved.status).toBe(200);
    const reapplied = await call(base, "POST", "/api/v1/creators/apply", undefined, {
      category: "FOOD", intro: "망원 맛집을 다시 정리해서 소개합니다.", plan: "점심 코스", channelUrl: null,
    });
    expect(reapplied.status).toBe(201);
    expect(reapplied.json.id).not.toBe(created.json.id);
    const after = await call(base, "GET", "/api/v1/me/creator");
    expect(after.json.history.map((row: { id: string }) => row.id)).toContain(created.json.id);
    expect((await call(base, "PATCH", "/api/v1/admin/creators/apply/" + reapplied.json.id, session, { approve: true })).status).toBe(200);
    creatorState.qualifications[ME_ID] = "SUSPENDED";
    const changed = await call(base, "PUT", "/api/v1/me/creator/payout-account", undefined,
      { bank: "우리은행", accountNumber: "123456789011", holder: "예시" });
    expect(changed).toMatchObject({ status: 200, json: { bank: "우리은행" } });
    expect((await call(base, "GET", "/api/v1/me/creator")).json.status).toBe("SUSPENDED");
    expect((await call(base, "POST", "/api/v1/creators/apply", undefined, { category: "ETC", intro: "정지 뒤에도 신청을 시도합니다.", plan: "안 됨", channelUrl: null })).json.code).toBe("ALREADY_CREATOR");
  });

  it("로그인 없이 관리자 목록을 열지 않고 기존 경로 헬퍼는 세션을 요구한다", () => {
    const guarded = requireAdmin({ method: "GET", path: "/api/v1/admin/creators/apply", handler: () => [] } satisfies Route);
    const ctx: Ctx = { params: {}, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} };
    expect(() => guarded.handler(ctx)).toThrowError(HttpError);
    expect(adminRoutes.some((route) => route.path.includes("creator-applications"))).toBe(false);
    expect(creatorRoutes.some((route) => route.path === "/api/v1/me/creator/applications")).toBe(false);
  });
});
