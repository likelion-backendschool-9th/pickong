import { expect, it } from "vitest";
import { HttpError, RawResponse, type Ctx, type Route } from "../router.ts";
import { adminCreatorGradeRoutes } from "./adminCreatorGrades.ts";
import { adminRoutes } from "./admin.ts";
import { adminAuthRoutes, requireAdmin } from "./adminAuth.ts";

const path = "/api/v1/admin";
const ctx: Ctx = { params: {}, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} };
const route = (suffix: string) => adminAuthRoutes.find(({ path: p }) => p === path + "/auth/" + suffix)!;
const handler = (method: "GET" | "POST") => requireAdmin({ method, path: path + "/places", handler: () => "allowed" } satisfies Route);
function cookie(response: RawResponse) {
  const header = response.headers["Set-Cookie"];
  return (typeof header === "string" ? header : header[0]).split(";")[0].split("=")[1];
}
function login(username: string, existing: Record<string, string> = {}) {
  const xsrf = cookie(route("csrf").handler(ctx) as RawResponse);
  const auth: Ctx = { ...ctx, cookies: { "XSRF-TOKEN": xsrf, ...existing }, headers: { "x-xsrf-token": xsrf },
    body: { username, password: "mock-admin" } };
  const signedIn = route("login").handler(auth) as RawResponse;
  return { ...auth, cookies: { ...auth.cookies, pickong_admin_sid: cookie(signedIn) } };
}
it("등급 관리는 관리자 배정과 최고 관리자 정의 권한을 구분한다", () => {
  const find = (method: string, suffix: string) =>
    adminCreatorGradeRoutes.find((item) => item.method === method && item.path === path + suffix)!;
  const read = find("GET", "/creator-grades");
  const create = find("POST", "/creator-grades");
  const update = find("PATCH", "/creator-grades/:gradeId");
  const assign = find("PUT", "/creators/:userId/grade");
  const operator = login("mock-operator");
  const superAdmin = login("mock-super-admin");
  expect(() => read.handler(login("mock-staff"))).toThrow(HttpError);
  expect(read.handler(operator)).toMatchObject([{ id: 1, feeRate: 0.3 }]);
  const body = { name: "검증용 등급", feeRate: 0.35 };
  expect(() => create.handler({ ...operator, body })).toThrow("권한");
  expect(() => create.handler({ ...superAdmin, body: { ...body, feeRate: 0.351 } })).toThrow(HttpError);
  expect((create.handler({ ...superAdmin, body }) as RawResponse).status).toBe(201);
  expect(update.handler({ ...superAdmin, params: { gradeId: "2" }, body: { feeRate: 0.4 } }))
    .toMatchObject({ id: 2, feeRate: 0.4 });
  expect(assign.handler({ ...operator, params: { userId: "u-jimin" }, body: { gradeId: 2 } }))
    .toMatchObject({ gradeId: 2, feeRate: 0.4 });
});

it("API 사용량 Mock은 관리자 이상 조회와 최고 관리자 한도 변경 계약을 따른다 (#502)", () => {
  const read = adminRoutes.find(({ path: p }) => p === path + "/api-usage")!;
  const write = adminRoutes.find(({ path: p }) => p === path + "/api-usage/:id/limit")!;
  expect(() => read.handler(ctx)).toThrow(HttpError);
  expect(() => read.handler(login("mock-staff"))).toThrow(HttpError);
  expect(read.handler(login("mock-operator"))).toMatchObject({ alertConfigured: false });
  const admin = login("mock-super-admin");
  const mutation = { params: { id: "gemini" }, body: { monthlyLimit: 1, blockOnLimit: true } };
  expect(() => write.handler({ ...login("mock-operator"), ...mutation })).toThrow(HttpError);
  expect(() => write.handler({ ...admin, ...mutation, headers: {} })).toThrow("CSRF");
  expect(() => write.handler({ ...admin, ...mutation, params: { id: "missing" } }))
    .toThrow("사용량을 관리하는 API를 찾을 수 없어요.");
  expect(write.handler({ ...admin, ...mutation })).toMatchObject({
    id: "gemini", monthlyLimit: 1, blocked: true, daily: expect.any(Array), alerts: [],
  });
  expect(write.handler({ ...admin, ...mutation, body: { monthlyLimit: null, blockOnLimit: false } }))
    .toMatchObject({ id: "gemini", monthlyLimit: null, blocked: false });
});

it("관리자 Mock은 로그인 없이 조회를 막고, 스태프는 장소 쓰기를 못 한다 (#502)", () => {
  expect(() => handler("GET").handler(ctx)).toThrowError(HttpError);
  const staff = login("mock-staff");
  expect(route("me").handler(staff)).toMatchObject({ id: "3", username: "mock-staff", role: "STAFF" });
  expect(handler("GET").handler(staff)).toBe("allowed");
  expect(() => handler("POST").handler(staff)).toThrowError("권한");
});
it("쓰기에는 CSRF가 필요하고 로그인 재발급·로그아웃은 이전 세션을 무효화합니다", () => {
  const first = login("mock-operator");
  expect(handler("POST").handler(first)).toBe("allowed");
  expect(() => handler("POST").handler({ ...first, headers: {} })).toThrowError("CSRF");
  const next = login("mock-super-admin", { pickong_admin_sid: first.cookies.pickong_admin_sid });
  expect(() => route("me").handler(first)).toThrowError(HttpError);
  expect(route("me").handler(next)).toMatchObject({ role: "SUPER_ADMIN" });
  const logout = route("logout").handler(next) as RawResponse;
  expect(logout.status).toBe(204);
  expect(() => route("me").handler(next)).toThrowError(HttpError);
});

it("대시보드 통계는 관리자 이상에게만 네 집계를 반환한다", () => {
  const stats = adminRoutes.find((item) => item.path === path + "/stats")!;
  expect(() => stats.handler(login("mock-staff"))).toThrow(HttpError);
  expect(stats.handler(login("mock-operator"))).toMatchObject({
    pendingRefunds: expect.any(Number), scheduledSettlements: expect.any(Number), sanctionedUsers: 1, hiddenContents: 0,
  });
});

it("콘텐츠 통계 Mock은 실제 적용값과 허용된 조회 조건을 사용합니다", () => {
  const contents = adminRoutes.find(({ path: routePath }) => routePath === path + "/stats/contents")!;
  const admin = login("mock-operator");
  expect(contents.handler(admin)).toMatchObject({ applied: { days: 0, limit: 10 } });
  for (const days of [0, 7, 30, 90]) {
    expect(contents.handler({ ...admin, query: new URLSearchParams({ days: String(days), limit: "100" }) }))
      .toMatchObject({ applied: { days, limit: 100 } });
  }
  expect(() => contents.handler({ ...admin, query: new URLSearchParams({ days: "8" }) })).toThrow(HttpError);
  expect(() => contents.handler({ ...admin, query: new URLSearchParams({ limit: "11" }) })).toThrow(HttpError);
});

it("감사 CSV Mock은 최고 관리자 세션과 CSRF를 확인하고 요청을 기록합니다", () => {
  const csv = adminRoutes.find(({ path: routePath }) => routePath === path + "/audit-logs/export")!;
  const logs = adminRoutes.find(({ path: routePath }) => routePath === path + "/audit-logs")!;
  const body = { action: "HIDE_CONTENT", rowCount: 2, truncated: false };
  const admin = login("mock-super-admin");
  expect(() => csv.handler({ ...ctx, body })).toThrowError(HttpError);
  expect(() => csv.handler({ ...login("mock-operator"), body })).toThrowError(HttpError);
  expect(() => csv.handler({ ...admin, headers: {}, body })).toThrowError("CSRF");
  expect(() => csv.handler({ ...admin, body: { ...body, rowCount: -1 } })).toThrowError(HttpError);
  expect(csv.handler({ ...admin, body })).toBeUndefined();
  expect(logs.handler({ ...admin, query: new URLSearchParams({ action: "ADMIN_AUDIT_LOG_CSV_EXPORT" }) }))
    .toMatchObject({ items: [{ adminUsername: "mock-super-admin", actionType: "ADMIN_AUDIT_LOG_CSV_EXPORT" }] });
});

it("정산 Mock은 계좌 없이 목록을 조회하고 이체 및 지급을 차단합니다", () => {
  const getRoute = (method: string, suffix: string) =>
    adminRoutes.find((route) => route.method === method && route.path === path + "/settlements" + suffix)!;
  const list = getRoute("GET", "");
  expect(() => list.handler(ctx)).toThrow(HttpError);
  // 정산은 관리자 이상만 봅니다 (#502)
  expect(() => list.handler(login("mock-staff"))).toThrow(HttpError);
  const operator = login("mock-operator");
  const result = list.handler(operator);
  expect(result).toMatchObject({ items: [{ status: "PENDING", preTaxAmount: expect.any(Number) }, expect.anything()], hasNext: false });
  expect(JSON.stringify(result)).not.toMatch(/withholding|accountNumber|batchId/);
  const close = getRoute("POST", "/close");
  const closeBody = { sellerUsername: "missing-seller", period: "2026-01" };
  expect(() => close.handler({ ...operator, body: closeBody })).toThrow("권한");
  expect(() => close.handler({ ...login("mock-super-admin"), body: closeBody })).toThrow("판매자를 찾을 수 없어요.");
  const detail = getRoute("GET", "/:id").handler({ ...operator, params: { id: "st-2" } });
  expect(detail).toMatchObject({ sales: { items: expect.any(Array) }, events: { items: [{ action: "CLOSE" }] } });
  const hold = { params: { id: "st-2" }, body: { action: "HOLD", reason: "계좌 확인 중" } };
  const change = getRoute("POST", "/:id");
  expect(() => change.handler({ ...login("mock-staff"), ...hold })).toThrow(HttpError);
  expect(() => change.handler({ ...operator, ...hold, headers: {} })).toThrow("CSRF");
  expect(change.handler({ ...operator, ...hold })).toMatchObject({ status: "HELD" });
  expect(() => change.handler({ ...operator, ...hold })).toThrow("이미");
  expect(change.handler({ ...operator, ...hold, body: { action: "RELEASE" } })).toMatchObject({ status: "PENDING" });
  for (const endpoint of ["/transfers", "/paid"]) {
    expect(() => getRoute("POST", endpoint).handler(operator)).toThrow("지급 정책");
  }
});
