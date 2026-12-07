import { describe, expect, it } from "vitest";
import { ApiError } from "@/shared/api/errors";
import { isBackendMissing } from "./backendMissing";

describe("백엔드 준비 여부", () => {
  it("404만 아직 없는 API로 본다", () => {
    expect(isBackendMissing(new ApiError(404, "NOT_FOUND", "없어요"))).toBe(true);
    for (const status of [400, 401, 403, 500, 503]) expect(isBackendMissing(new ApiError(status, "X", "오류"))).toBe(false);
    expect(isBackendMissing(new Error("네트워크"))).toBe(false);
    expect(isBackendMissing(null)).toBe(false);
  });
});
