import { expect, it } from "vitest";
import { HttpError, RawResponse, type Ctx } from "../router.ts";
import { adminAccountRoutes } from "./adminAccounts.ts";
import { adminAuthRoutes, mockAdmins } from "./adminAuth.ts";

const base = "/api/v1/admin";
const empty: Ctx = { params: {}, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} };
const auth = (suffix: string) => adminAuthRoutes.find(({ path }) => path === base + "/auth/" + suffix)!;
const route = (method: string, suffix: string) => adminAccountRoutes.find((r) => r.method === method && r.path === base + "/accounts" + suffix)!;
const cookie = (response: RawResponse) => {
  const header = response.headers["Set-Cookie"];
  return (typeof header === "string" ? header : header[0]).split(";")[0].split("=")[1];
};
function login(username: string, password = "mock-admin"): Ctx {
  const xsrf = cookie(auth("csrf").handler(empty) as RawResponse);
  const signed = { ...empty, cookies: { "XSRF-TOKEN": xsrf }, headers: { "x-xsrf-token": xsrf }, body: { username, password } };
  return { ...signed, body: undefined, cookies: { ...signed.cookies, pickong_admin_sid: cookie(auth("login").handler(signed) as RawResponse) } };
}
const call = (ctx: Ctx, method: string, suffix: string, params: Record<string, string> = {}, body?: unknown) =>
  route(method, suffix).handler({ ...ctx, params, body }) as any;
const code = (fn: () => unknown) => {
  try { fn(); } catch (error) { return error instanceof HttpError ? error.status : -1; }
  return 200;
};

it("관리자 계정 mock은 계층대로 보이고 만들 수 있다 (#502)", () => {
  const operator = login("mock-operator");
  const ids = call(operator, "GET", "").map((a: { username: string }) => a.username);
  expect(ids).toEqual(["mock-operator", "mock-staff"]);
  expect(code(() => call(operator, "POST", "", {}, { username: "ops-new", password: "abcd1234", role: "OPERATOR" }))).toBe(403);
  const created = call(operator, "POST", "", {}, { username: "staff-new", password: "abcd1234", role: "STAFF" });
  expect(created).toMatchObject({ role: "STAFF", createdBy: "mock-operator", manageable: true, roleChangeable: false });
  expect(code(() => call(login("mock-staff"), "GET", ""))).toBe(403);
});

it("정지된 스태프는 다음 요청부터 401이고 해제하면 다시 로그인한다", () => {
  const superAdmin = login("mock-super-admin");
  const staff = login("mock-staff");
  const target = mockAdmins.find((a) => a.username === "mock-staff")!;
  expect(call(superAdmin, "POST", "/:id/suspend", { id: target.id }, { reason: "오처리" })).toMatchObject({ status: "DISABLED" });
  expect(code(() => auth("me").handler(staff))).toBe(401);
  expect(code(() => call(superAdmin, "POST", "/:id/suspend", { id: target.id }, { reason: "다시" }))).toBe(409);
  call(superAdmin, "POST", "/:id/restore", { id: target.id });
  expect(auth("me").handler(login("mock-staff"))).toMatchObject({ role: "STAFF" });
  const actions = call(superAdmin, "GET", "/:id/actions", { id: "1" });
  expect(actions.items.slice(0, 2).map((log: { actionType: string }) => log.actionType)).toEqual(["RESTORE_ADMIN_ACCOUNT", "SUSPEND_ADMIN_ACCOUNT"]);
});

it("비밀번호를 초기화하면 그 관리자의 기존 세션은 401이고 새 비밀번호로 다시 로그인한다", () => {
  const operator = login("mock-operator");
  const staff = login("mock-staff");
  const target = mockAdmins.find((a) => a.username === "mock-staff")!;
  try {
    expect(call(operator, "PUT", "/:id/password", { id: target.id }, { password: "newpass99" })).toBeUndefined();
    expect(code(() => auth("me").handler(staff))).toBe(401);
    expect(auth("me").handler(operator)).toMatchObject({ role: "OPERATOR" });
    expect(auth("me").handler(login("mock-staff", "newpass99"))).toMatchObject({ role: "STAFF" });
  } finally {
    target.password = "mock-admin";
  }
});
