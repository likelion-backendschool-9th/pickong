import { NextRequest } from "next/server";
import { afterEach, expect, it, vi } from "vitest";
import { proxy } from "./proxy";

const detail = "/api/v1/places/6f335aff-6bb4-4b32-8d04-98fcbaef1042";
const list = "/api/v1/places?bbox=126,37,127,38&category=CAFE&cluster=false";
const saved = "/api/v1/saved-places";
const backend = "http://backend.example.invalid";
const rewrite = (path: string, method = "GET") =>
  proxy(new NextRequest("http://localhost:3000" + path, { method })).headers.get("x-middleware-rewrite");

afterEach(() => {
  vi.unstubAllEnvs();
  vi.resetModules();
});

it("선택적 회원 지도 모드는 URL 힌트 없이 GET과 기존 저장 API만 백엔드로 보냅니다", () => {
  vi.stubEnv("MEMBER_MAP_BACKEND", "1");
  vi.stubEnv("BACKEND_URL", backend);
  expect(rewrite(list)).toBe(backend + list);
  expect(rewrite(detail)).toBe(backend + detail);
  for (const method of ["GET", "POST", "PATCH", "DELETE"]) {
    expect(rewrite(saved, method)).toBe(backend + saved);
  }
  expect(rewrite("/api/v1/places", "POST")).toBeNull();
  expect(rewrite("/api/v1/places/search?q=test")).toBeNull();
  expect(rewrite("/api/v1/places/p42")).toBeNull();
  expect(rewrite(detail, "POST")).toBeNull();
});

it("Mixed·Real에서는 미구현 크리에이터 API를 Mock으로 넘기지 않습니다", () => {
  vi.stubEnv("BACKEND_URL", backend);
  const blocked = proxy(new NextRequest("http://localhost:3000/api/v1/me/creator/earnings", {
    method: "GET",
    headers: { cookie: "pickong_admin_sid=real-session", authorization: "Bearer member", "x-xsrf-token": "real-csrf" },
  }));
  expect(blocked.status).toBe(404);
  expect(blocked.headers.get("x-middleware-rewrite")).toBeNull();
  expect(blocked.headers.get("set-cookie")).toBeNull();
});

it("Mixed·Real에서는 관리자 summary를 Mock으로 넘기지 않습니다", () => {
  vi.stubEnv("BACKEND_URL", backend);
  const blocked = proxy(new NextRequest("http://localhost:3000/api/v1/admin/summary", {
    headers: { cookie: "pickong_admin_sid=real-session", authorization: "Bearer member", "x-xsrf-token": "real-csrf" },
  }));
  expect(blocked.status).toBe(404);
  expect(blocked.headers.get("x-middleware-rewrite")).toBeNull();
  expect(blocked.headers.get("set-cookie")).toBeNull();
});

it("Mock-only에서는 계좌·수익·summary를 기존 rewrite에 맡깁니다", () => {
  vi.stubEnv("BACKEND_URL", "");
  vi.stubEnv("API_BASE_URL", "http://localhost:4000");
  for (const path of ["/api/v1/me/creator/account", "/api/v1/admin/summary"]) {
    const response = proxy(new NextRequest("http://localhost:3000" + path, { method: path.endsWith("account") ? "PUT" : "GET" }));
    expect(response.headers.get("x-middleware-rewrite")).toBeNull();
    expect(response.status).not.toBe(404);
  }
});

it("기본 설정은 기존 회원 지도·상세·저장 라우팅을 유지합니다", () => {
  vi.stubEnv("MEMBER_MAP_BACKEND", "");
  vi.stubEnv("BACKEND_URL", backend);
  expect(rewrite(list)).toBeNull();
  expect(rewrite(detail)).toBeNull();
  expect(rewrite(saved, "POST")).toBeNull();
});

it("관리자 상세 rewrite는 source의 사진 경로 제외 조건을 destination에 복사하지 않습니다", async () => {
  vi.stubEnv("BACKEND_URL", "http://backend.example.invalid:8080");
  const { default: nextConfig } = await import("../next.config");
  const routes = await nextConfig.rewrites?.();
  if (!Array.isArray(routes)) throw new Error("Expected ordered rewrites");
  const sources = routes.map(({ source }) => source);
  const count = sources.indexOf("/api/v1/admin/creators/apply/count");
  const list = sources.indexOf("/api/v1/admin/creators/apply");
  const review = sources.indexOf("/api/v1/admin/creators/apply/:applicationId");
  expect(count).toBeGreaterThanOrEqual(0);
  expect(list).toBeGreaterThan(count);
  expect(review).toBeGreaterThan(list);
  expect(sources).toContain("/api/v1/creators/apply");
  expect(sources).toContain("/api/v1/me/creator");
  expect(sources.some((source) => source === "/api/v1/me/creator/:path*" || source === "/api/v1/creators/:path*" || source === "/api/v1/admin/:path*")).toBe(false);
  expect(routes.find(({ source }) => source.startsWith("/api/v1/admin/places/:placeId"))).toEqual({
    source: "/api/v1/admin/places/:placeId((?!mock-media(?:/|$))[^/]+)",
    destination: "http://backend.example.invalid:8080/api/v1/admin/places/:placeId",
  });
});
