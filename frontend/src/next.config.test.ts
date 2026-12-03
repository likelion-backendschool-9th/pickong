import { afterEach, describe, expect, it, vi } from "vitest";
import { NextRequest } from "next/server";
import { proxy } from "./proxy";

vi.mock("server-only", () => ({}));

const mock = "http://127.0.0.1:4000";
const backend = "http://127.0.0.1:8080";
const routes = [
  "/api/v1/saved-places",
  "/api/v1/place-submissions",
  "/api/v1/admin/place-submissions/:path*",
];

afterEach(() => vi.unstubAllEnvs());

async function rewrites(apiBase: string, backendUrl?: string) {
  vi.resetModules();
  vi.stubEnv("API_BASE_URL", apiBase);
  vi.stubEnv("BACKEND_URL", backendUrl);
  return (await import("../next.config")).default.rewrites!();
}

describe("장소 제보 API 라우팅", () => {
  it.each([mock, backend])("API_BASE_URL 단독 설정이면 모든 제보 관련 API를 %s에 보낸다", async (base) => {
    expect(await rewrites(base)).toEqual([{ source: "/api/:path*", destination: base + "/api/:path*" }]);
  });

  it("혼합 모드에서 저장 목록, 회원 접수, 관리자 목록·상세·심사가 같은 백엔드에 연결된다", async () => {
    const rules = await rewrites(mock, backend);
    expect(rules).toEqual(expect.arrayContaining(routes.map((source) => ({ source, destination: backend + source }))));
    expect((rules as Array<{ source: string; destination: string }>).at(-1)).toEqual({
      source: "/api/:path*", destination: mock + "/api/:path*",
    });
  });

  it.each(["0", "1"])("MEMBER_MAP_BACKEND=%s는 기존 공개 지도 조회 정책을 유지한다", async (flag) => {
    await rewrites(mock, backend);
    vi.stubEnv("MEMBER_MAP_BACKEND", flag);
    const path = "/api/v1/places?bbox=126,37,128,38&system=true";
    const result = proxy(new NextRequest("http://localhost:3000" + path));
    expect(result.headers.get("x-middleware-rewrite")).toBe(flag === "1" ? backend + path : null);
  });
});
