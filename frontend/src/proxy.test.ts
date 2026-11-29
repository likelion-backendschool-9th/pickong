import { NextRequest } from "next/server";
import { afterEach, describe, expect, it, vi } from "vitest";
import { proxy } from "./proxy";

const scoped = "/api/v1/places?bbox=126,37,127,38&category=CAFE&cluster=false&_map=member";
const request = (path: string, method = "GET") => new NextRequest(`http://localhost:3000${path}`, { method });
afterEach(() => {
  vi.unstubAllEnvs();
  vi.resetModules();
});

describe("회원 지도 선택적 프록시", () => {
  it("격리 플래그가 있는 회원 지도 GET만 백엔드로 전달합니다", () => {
    vi.stubEnv("MEMBER_MAP_BACKEND", "1");
    vi.stubEnv("BACKEND_URL", "http://backend.example.invalid:8080/");
    const rewrite = proxy(request(scoped)).headers.get("x-middleware-rewrite");
    expect(rewrite).not.toBeNull();
    const upstream = new URL(rewrite!);
    expect(upstream.pathname).toBe("/api/v1/places");
    expect(Object.fromEntries(upstream.searchParams)).toEqual({ bbox: "126,37,127,38", category: "CAFE", cluster: "false" });
    for (const method of ["POST", "PATCH", "DELETE", "OPTIONS"]) {
      expect(proxy(request(scoped, method)).headers.get("x-middleware-rewrite")).toBeNull();
    }
    for (const path of ["/api/v1/places?bbox=test", "/api/v1/places/search?_map=member", "/api/v1/places/place?_map=member"]) {
      expect(proxy(request(path)).headers.get("x-middleware-rewrite")).toBeNull();
    }
  });

  it("백엔드가 설정돼도 기본 회원 지도 라우팅은 유지합니다", () => {
    vi.stubEnv("MEMBER_MAP_BACKEND", "");
    vi.stubEnv("BACKEND_URL", "http://backend.example.invalid");
    expect(proxy(request(scoped)).headers.get("x-middleware-next")).toBe("1");
  });

  it("지도에서 고른 실제 UUID의 상세 GET만 백엔드로 보냅니다", () => {
    vi.stubEnv("MEMBER_MAP_BACKEND", "1");
    vi.stubEnv("BACKEND_URL", "http://backend.example.invalid");
    const path = "/api/v1/places/6f335aff-6bb4-4b32-8d04-98fcbaef1042";
    const scoped = `${path}?_map=member`;
    expect(proxy(request(scoped)).headers.get("x-middleware-rewrite")).toBe(`http://backend.example.invalid${path}`);
    expect(proxy(request(path)).headers.get("x-middleware-rewrite")).toBeNull();
    expect(proxy(request(scoped, "POST")).headers.get("x-middleware-rewrite")).toBeNull();
    expect(proxy(request("/api/v1/places/search?_map=member")).headers.get("x-middleware-rewrite")).toBeNull();
  });
});

it("관리자 상세 rewrite는 source의 사진 경로 제외 조건을 destination에 복사하지 않습니다", async () => {
  vi.stubEnv("BACKEND_URL", "http://backend.example.invalid:8080");
  const { default: nextConfig } = await import("../next.config");
  const routes = await nextConfig.rewrites?.();
  if (!Array.isArray(routes)) throw new Error("Expected ordered rewrites");
  expect(routes.find(({ source }) => source.startsWith("/api/v1/admin/places/:placeId"))).toEqual({
    source: "/api/v1/admin/places/:placeId((?!mock-media(?:/|$))[^/]+)",
    destination: "http://backend.example.invalid:8080/api/v1/admin/places/:placeId",
  });
});
