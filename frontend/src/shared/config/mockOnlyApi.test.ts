import { afterEach, describe, expect, it, vi } from "vitest";
import { mockOnlyApi } from "./mockOnlyApi.server";

vi.mock("server-only", () => ({}));

afterEach(() => vi.unstubAllEnvs());

describe("mockOnlyApi", () => {
  it("공식 Mock 포트만 Mock-only로 본다", () => {
    vi.stubEnv("BACKEND_URL", "");
    vi.stubEnv("API_BASE_URL", "http://localhost:4000");
    expect(mockOnlyApi()).toBe(true);
    vi.stubEnv("API_BASE_URL", "http://127.0.0.1:4000/");
    expect(mockOnlyApi()).toBe(true);
    vi.stubEnv("API_BASE_URL", "http://host.docker.internal:4000");
    expect(mockOnlyApi()).toBe(true);
  });

  it("Mixed와 실제 백엔드 주소에서는 Mock 전용 기능을 열지 않는다", () => {
    vi.stubEnv("API_BASE_URL", "http://localhost:4000");
    vi.stubEnv("BACKEND_URL", "http://localhost:8080");
    expect(mockOnlyApi()).toBe(false);
    vi.stubEnv("BACKEND_URL", "");
    for (const base of [
      "http://localhost:8080",
      "http://backend:8080",
      "http://localhost:9090",
      "https://api.pickong.example",
      "http://api.pickong.example",
      "not a url",
    ]) {
      vi.stubEnv("API_BASE_URL", base);
      expect(mockOnlyApi(), base).toBe(false);
    }
  });
});
