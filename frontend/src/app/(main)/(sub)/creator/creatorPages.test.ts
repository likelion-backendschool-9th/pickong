import { renderToStaticMarkup } from "react-dom/server";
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

describe("미구현 크리에이터 페이지", () => {
  it("Mixed·Real 직접 진입은 화면을 마운트하지 않는다", async () => {
    vi.stubEnv("BACKEND_URL", "http://127.0.0.1:8080");
    const fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);
    const account = renderToStaticMarkup(await PayoutAccountPage());
    const earnings = renderToStaticMarkup(await EarningsPage());
    expect(account).toContain("계좌 등록은 아직 연결되지 않았어요.");
    expect(earnings).toContain("수익과 정산은 아직 연결되지 않았어요.");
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
