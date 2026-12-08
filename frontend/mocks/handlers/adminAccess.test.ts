import { expect, it } from "vitest";
import { HttpError, RawResponse, type Ctx } from "../router.ts";
import { adminAccessRoutes } from "./adminAccess.ts";
import { adminAuthRoutes } from "./adminAuth.ts";

const base = "/api/v1/admin";
const empty: Ctx = { params: {}, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} };
const auth = (suffix: string) => adminAuthRoutes.find(({ path }) => path === base + "/auth/" + suffix)!;
const route = (method: string, suffix: string) => adminAccessRoutes.find((r) => r.method === method && r.path === base + suffix)!;
const cookie = (response: RawResponse) => {
  const header = response.headers["Set-Cookie"];
  return (typeof header === "string" ? header : header[0]).split(";")[0].split("=")[1];
};
function login(username: string, ip = "198.51.100.1"): Ctx {
  const xsrf = cookie(auth("csrf").handler(empty) as RawResponse);
  const signed = { ...empty, cookies: { "XSRF-TOKEN": xsrf }, headers: { "x-xsrf-token": xsrf, "x-forwarded-for": ip }, body: { username, password: "mock-admin" } };
  const response = auth("login").handler(signed) as RawResponse;
  return { ...signed, body: undefined, cookies: { ...signed.cookies, pickong_admin_sid: cookie(response) } };
}
const status = (fn: () => unknown) => {
  try { fn(); } catch (error) { return error instanceof HttpError ? `${error.status} ${error.code}` : "?"; }
  return "200";
};

it("IP 차단 mock: 막은 IP는 관리자 로그인 · API가 403이고 실패로 남는다 (#502)", () => {
  const superAdmin = login("mock-super-admin");
  const created = route("POST", "/ip-blocks").handler({ ...superAdmin, body: { ip: "203.0.113.200", duration: "1D", reason: "테스트" } }) as { id: number; active: boolean };
  expect(created.active).toBe(true);
  expect(status(() => login("mock-staff", "203.0.113.200"))).toBe("403 ADMIN_IP_BLOCKED");
  const staffElsewhere = login("mock-staff", "198.51.100.2");
  expect(status(() => route("GET", "/access-logs").handler({ ...staffElsewhere, headers: { ...staffElsewhere.headers, "x-forwarded-for": "203.0.113.200" } })))
    .toBe("403 ADMIN_IP_BLOCKED");
  const logs = route("GET", "/access-logs").handler({ ...superAdmin, query: new URLSearchParams({ ip: "203.0.113.200" }) }) as { items: { failureReason: string; ipBlocked: boolean }[] };
  expect(logs.items[0]).toMatchObject({ failureReason: "BLOCKED_IP", ipBlocked: true });
  expect(status(() => route("POST", "/ip-blocks").handler({ ...superAdmin, body: { ip: "198.51.100.1", duration: "1H", reason: "내 IP" } })))
    .toBe("400 CANNOT_BLOCK_OWN_IP");
});

it("관리자는 최고 관리자가 막은 차단을 못 풀고 관리자가 막은 것만 푼다", () => {
  const operator = login("mock-operator", "198.51.100.3");
  const list = route("GET", "/ip-blocks").handler(operator) as { id: number; blockedByRole: string; releasable: boolean }[];
  const bySuper = list.find((block) => block.blockedByRole === "SUPER_ADMIN")!;
  expect(bySuper.releasable).toBe(false);
  expect(status(() => route("DELETE", "/ip-blocks/:id").handler({ ...operator, params: { id: String(bySuper.id) } }))).toBe("403 FORBIDDEN");
  const mine = route("POST", "/ip-blocks").handler({ ...operator, body: { ip: "203.0.113.201", duration: "PERMANENT", reason: "테스트" } }) as { id: number };
  expect(route("DELETE", "/ip-blocks/:id").handler({ ...operator, params: { id: String(mine.id) }, body: { reason: "오탐" } }))
    .toMatchObject({ active: false, releasedBy: "mock-operator", releaseReason: "오탐" });
  expect(status(() => route("GET", "/ip-blocks").handler(login("mock-staff", "198.51.100.4")))).toBe("403 FORBIDDEN");
});
