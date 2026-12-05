import { beforeEach, describe, expect, it, vi } from "vitest";

const requestPayment = vi.fn();
const payment = vi.fn(() => ({ requestPayment }));
const loadTossPayments = vi.fn(async () => ({ payment }));

vi.mock("@tosspayments/tosspayments-sdk", () => ({ loadTossPayments }));

const { requestCardCheckout, testCheckoutEnabled } = await import("./tossCheckout");

const memory = new Map<string, string>();

beforeEach(() => {
  vi.stubEnv("NEXT_PUBLIC_TOSS_CLIENT_KEY", "");
  requestPayment.mockReset();
  requestPayment.mockResolvedValue(undefined);
  payment.mockClear();
  loadTossPayments.mockClear();
  memory.clear();
  vi.stubGlobal("sessionStorage", {
    getItem: (key: string) => memory.get(key) ?? null,
    setItem: (key: string, value: string) => memory.set(key, value),
    clear: () => memory.clear(),
  });
});

describe("테스트 결제창", () => {
  it("테스트 클라이언트 키가 없으면 결제창을 열지 않습니다", async () => {
    expect(testCheckoutEnabled()).toBe(false);
    await expect(requestCardCheckout({
      amount: 500, orderId: "p1", orderName: "제목", successUrl: "https://app/success", failUrl: "https://app/fail",
    })).rejects.toThrow("테스트 결제 환경이 아니에요.");
    expect(loadTossPayments).not.toHaveBeenCalled();
  });

  it("운영 키로는 초기화하지 않습니다", async () => {
    vi.stubEnv("NEXT_PUBLIC_TOSS_CLIENT_KEY", "live_ck_unit");
    expect(testCheckoutEnabled()).toBe(false);
    await expect(requestCardCheckout({
      amount: 500, orderId: "p1", orderName: "제목", successUrl: "https://app/success", failUrl: "https://app/fail",
    })).rejects.toThrow("테스트 결제 환경이 아니에요.");
  });

  it("카드 통합결제창에 서버 금액과 주문번호를 넘깁니다", async () => {
    vi.stubEnv("NEXT_PUBLIC_TOSS_CLIENT_KEY", "test_ck_unit");
    await requestCardCheckout({
      amount: 500, orderId: "p-order", orderName: "카페 모음", successUrl: "https://app/checkout/success", failUrl: "https://app/checkout/fail",
    });
    expect(loadTossPayments).toHaveBeenCalledWith("test_ck_unit");
    expect(requestPayment).toHaveBeenCalledWith(expect.objectContaining({
      method: "CARD",
      amount: { currency: "KRW", value: 500 },
      orderId: "p-order",
      orderName: "카페 모음",
      card: { flowMode: "DEFAULT" },
    }));
  });

  it("결제창을 여는 동안 다시 열지 않습니다", async () => {
    vi.stubEnv("NEXT_PUBLIC_TOSS_CLIENT_KEY", "test_ck_unit");
    let release: () => void = () => {};
    requestPayment.mockImplementation(() => new Promise<void>((resolve) => { release = resolve; }));
    const first = requestCardCheckout({
      amount: 500, orderId: "p1", orderName: "제목", successUrl: "https://app/s", failUrl: "https://app/f",
    });
    await vi.waitFor(() => expect(requestPayment).toHaveBeenCalledTimes(1));
    await expect(requestCardCheckout({
      amount: 500, orderId: "p1", orderName: "제목", successUrl: "https://app/s", failUrl: "https://app/f",
    })).rejects.toThrow("이미 결제창을 열고 있어요.");
    release();
    await first;
  });
});
