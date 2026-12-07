import { loadTossPayments } from "@tosspayments/tosspayments-sdk";

const CUSTOMER_KEY = "pickong.toss.customer";
let opening = false;

/** 테스트 클라이언트 키만 결제창에 씁니다. 운영 키와 시크릿 키는 열지 않습니다. */
export function testTossClientKey(): string | null {
  const key = process.env.NEXT_PUBLIC_TOSS_CLIENT_KEY ?? "";
  return key.startsWith("test_ck_") ? key : null;
}

export function testCheckoutEnabled(): boolean {
  return testTossClientKey() != null;
}

export function checkoutBusy(): boolean {
  return opening;
}

function customerKey(): string {
  const saved = sessionStorage.getItem(CUSTOMER_KEY);
  if (saved && saved.length >= 22 && saved.length <= 50) return saved;
  const created = crypto.randomUUID();
  sessionStorage.setItem(CUSTOMER_KEY, created);
  return created;
}

/** 카드·간편결제 통합결제창. 금액과 주문번호는 서버 준비 응답만 받습니다. */
export async function requestCardCheckout(input: {
  amount: number;
  orderId: string;
  orderName: string;
  successUrl: string;
  failUrl: string;
}): Promise<void> {
  const clientKey = testTossClientKey();
  if (!clientKey) throw new Error("테스트 결제 환경이 아니에요.");
  if (opening) throw new Error("이미 결제창을 열고 있어요.");
  opening = true;
  try {
    const tossPayments = await loadTossPayments(clientKey);
    const payment = tossPayments.payment({ customerKey: customerKey() });
    await payment.requestPayment({
      method: "CARD",
      amount: { currency: "KRW", value: input.amount },
      orderId: input.orderId,
      orderName: input.orderName.slice(0, 100),
      successUrl: input.successUrl,
      failUrl: input.failUrl,
      card: { flowMode: "DEFAULT" },
    });
  } finally {
    opening = false;
  }
}
