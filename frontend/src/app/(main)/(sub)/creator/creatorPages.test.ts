import { afterEach, describe, expect, it, vi } from "vitest";

vi.mock("server-only", () => ({}));
import PayoutAccountPage from "./account/page";
import EarningsPage from "./earnings/page";
import { PayoutAccountScreen } from "./account/PayoutAccountScreen";
import { EarningsScreen } from "./earnings/EarningsScreen";

afterEach(() => {
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

vi.mock("next/navigation", () => ({ useRouter: () => ({ replace: vi.fn(), push: vi.fn(), back: vi.fn() }) }));
vi.mock("next/server", () => ({ connection: async () => {} }));

describe("크리에이터 하위 페이지", () => {
  it("계좌와 수익 화면을 실제 모드에서도 반환한다", async () => {
    vi.stubEnv("BACKEND_URL", "http://127.0.0.1:8080");
    const fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);
    expect((await PayoutAccountPage()).type).toBe(PayoutAccountScreen);
    expect((await EarningsPage()).type).toBe(EarningsScreen);
    expect(fetchMock).not.toHaveBeenCalled();
    vi.unstubAllGlobals();
  });

  it("Mock-only에서는 기존 화면 컴포넌트를 반환한다", async () => {
    vi.stubEnv("BACKEND_URL", "");
    vi.stubEnv("API_BASE_URL", "http://127.0.0.1:4000");
    expect((await PayoutAccountPage()).type).toBe(PayoutAccountScreen);
    expect((await EarningsPage()).type).toBe(EarningsScreen);
  });
});
