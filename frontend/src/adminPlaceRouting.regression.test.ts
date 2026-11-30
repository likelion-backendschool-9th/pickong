import { getPathMatch } from "next/dist/shared/lib/router/utils/path-match";
import { afterEach, expect, it, vi } from "vitest";

const mock = "http://mock.example.invalid:4000";
const spring = "http://spring.example.invalid:8080";
const springPaths = [
  "/api/v1/admin/auth/csrf", "/api/v1/admin/auth/login", "/api/v1/admin/auth/me", "/api/v1/admin/auth/logout",
  "/api/v1/admin/media/presigned", "/api/v1/admin/media/1/confirm",
  "/api/v1/admin/places", "/api/v1/admin/places/11111111-1111-4111-8111-111111111111",
  "/api/v1/auth/oauth2/authorization/kakao", "/api/v1/feeds/123", "/api/v1/media/presigned",
  "/api/v1/conversations/123",
];
const mockPaths = [
  "/api/v1/admin/media/1/upload", "/api/v1/admin/places/mock-media/11111111-1111-4111-8111-111111111111",
];

afterEach(() => {
  vi.unstubAllEnvs();
  vi.resetModules();
});

it.each([undefined, spring])("Next rewrite 규칙을 순서대로 매칭해 업로드·조회 경계를 유지한다 (%s)", async (backend) => {
  vi.stubEnv("API_BASE_URL", mock);
  vi.stubEnv("BACKEND_URL", backend);
  const { default: config } = await import("../next.config");
  const rules = await config.rewrites?.();
  if (!Array.isArray(rules)) throw new Error("Expected ordered rewrites");
  const destination = (path: string) => rules.find(({ source }) => getPathMatch(source)(path) !== false)?.destination;
  for (const path of springPaths) expect(new URL(destination(path) ?? "").origin).toBe(backend ?? mock);
  for (const path of mockPaths) expect(new URL(destination(path) ?? "").origin).toBe(mock);
});

it("개발 로그 제외는 관리자 토큰 PUT 경로에만 적용된다", async () => {
  const { default: config } = await import("../next.config");
  const logging = config.logging;
  const incoming = logging && logging.incomingRequests;
  if (!incoming || typeof incoming !== "object") throw new Error("Expected scoped request logging");
  const ignored = (path: string) => incoming.ignore?.some((pattern) => pattern.test(path));
  expect(ignored("/api/v1/admin/media/1/upload?token=synthetic")).toBe(true);
  for (const path of [...springPaths, mockPaths[1], "/api/v1/media/file/upload"]) expect(ignored(path)).toBe(false);
});
