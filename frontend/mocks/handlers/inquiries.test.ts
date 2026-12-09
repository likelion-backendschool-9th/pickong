import { expect, it } from "vitest";
import { RawResponse, type Ctx } from "../router.ts";
import { inquiryRoutes } from "./inquiries.ts";
import { adminAuthRoutes, MOCK_ADMIN_PASSWORD } from "./adminAuth.ts";

const empty: Ctx = { params: {}, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} };
const cookie = (response: RawResponse) => {
  const value = response.headers["Set-Cookie"];
  return (typeof value === "string" ? value : value[0]).split(";")[0].split("=")[1];
};
const auth = (suffix: string) => adminAuthRoutes.find((r) => r.path === `/api/v1/admin/auth/${suffix}`)!;
function login(): Ctx {
  const csrf = cookie(auth("csrf").handler(empty) as RawResponse);
  const ctx = { ...empty, cookies: { "XSRF-TOKEN": csrf }, headers: { "x-xsrf-token": csrf }, body: { username: "mock-operator", password: MOCK_ADMIN_PASSWORD } };
  return { ...ctx, body: undefined, cookies: { ...ctx.cookies, pickong_admin_sid: cookie(auth("login").handler(ctx) as RawResponse) } };
}
const call = (ctx: Ctx, method: string, path: string, body?: unknown, params: Record<string, string> = {}) =>
  inquiryRoutes.find((r) => r.method === method && r.path === `/api/v1${path}`)!.handler({ ...ctx, body, params });
const createdId = (response: unknown) => JSON.parse(String((response as RawResponse).body)).id as string;

it("연결 건수와 적용 시각이 유지되고 회원 응답에는 내부 정보가 없다", () => {
  const admin = login();
  const inquiryId = createdId(call(empty, "POST", "/inquiries", { type: "OTHER", content: "문의" }));
  const id = createdId(call(admin, "POST", "/admin/voc/improvements", { title: "설정 개선" }));
  call(admin, "PUT", "/admin/inquiries/:id/improvement", { improvementId: id }, { id: inquiryId });
  const task = () => (call(admin, "GET", "/admin/voc/improvements") as { id: string; linkedInquiries: number; releasedAt: string | null }[]).find((item) => item.id === id)!;
  expect(task().linkedInquiries).toBe(1);
  call(admin, "PATCH", "/admin/voc/improvements/:id", { status: "RELEASED" }, { id });
  const releasedAt = task().releasedAt;
  expect(releasedAt).not.toBeNull();
  call(admin, "PATCH", "/admin/voc/improvements/:id", { status: "RELEASED" }, { id });
  expect(task().releasedAt).toBe(releasedAt);
  expect(call(empty, "GET", "/inquiries/:id", undefined, { id: inquiryId })).not.toHaveProperty("improvementId");
  call(admin, "PUT", "/admin/inquiries/:id/improvement", { improvementId: null }, { id: inquiryId });
  expect(task().linkedInquiries).toBe(0);
  call(admin, "PATCH", "/admin/voc/improvements/:id", { status: "OPEN" }, { id });
  expect(task().releasedAt).toBeNull();
});

it("상태를 저장한 과제가 목록 맨 위로 올라간다", () => {
  const admin = login();
  const older = createdId(call(admin, "POST", "/admin/voc/improvements", { title: "먼저 만든 과제" }));
  createdId(call(admin, "POST", "/admin/voc/improvements", { title: "나중에 만든 과제" }));
  call(admin, "PATCH", "/admin/voc/improvements/:id", { status: "IN_PROGRESS" }, { id: older });
  expect((call(admin, "GET", "/admin/voc/improvements") as { id: string }[])[0].id).toBe(older);
});

it("비로그인 요청과 잘못된 과제 입력을 거절한다", () => {
  expect(() => call(empty, "GET", "/admin/voc/improvements")).toThrow();
  const admin = login();
  expect(() => call(admin, "POST", "/admin/voc/improvements", { title: " " })).toThrow();
  expect(() => call(admin, "PATCH", "/admin/voc/improvements/:id", { status: "RELEASED" }, { id: crypto.randomUUID() })).toThrow();
});
