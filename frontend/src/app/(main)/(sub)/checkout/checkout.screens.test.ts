import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement, type ReactNode } from "react";
import { renderToString } from "react-dom/server";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { PaymentResult } from "./_api/paymentApi";
import { CheckoutScreen } from "./[collectionId]/CheckoutScreen";
import { CheckoutFailScreen } from "./fail/CheckoutFailScreen";
import { CheckoutSuccessScreen } from "./success/CheckoutSuccessScreen";

const fixture = vi.hoisted(() => ({
  params: new URLSearchParams(),
  canPurchase: false,
  replace: vi.fn(),
}));

vi.mock("next/link", () => ({
  default: ({ href, children }: { href: string; children: ReactNode }) => createElement("a", { href }, children),
}));
vi.mock("next/navigation", () => ({
  useSearchParams: () => fixture.params,
  useRouter: () => ({ replace: fixture.replace }),
}));
vi.mock("@/entities/collection", () => ({
  useCollection: () => ({
    data: { title: "결제 테스트", price: 500, canPurchase: fixture.canPurchase },
    isPending: false,
    isError: false,
    isSignedIn: true,
  }),
}));

function render(screen: ReactNode, payment?: PaymentResult): string {
  const client = new QueryClient();
  if (payment) client.setQueryData(["me", "payments"], [payment]);
  return renderToString(createElement(QueryClientProvider, { client }, screen));
}

afterEach(() => {
  vi.unstubAllGlobals();
  fixture.params = new URLSearchParams();
  fixture.canPurchase = false;
});

describe("checkout screens", () => {
  it("renders both return pages identically with empty, populated or blocked storage", () => {
    const screens = [createElement(CheckoutSuccessScreen), createElement(CheckoutFailScreen)];
    fixture.params = new URLSearchParams("orderId=order-1&paymentKey=key&amount=500");
    vi.stubGlobal("sessionStorage", undefined);
    const initial = screens.map((screen) => render(screen));
    const getItem = vi.fn().mockReturnValue(JSON.stringify({ orderId: "order-1", collectionId: "stored", amount: 500 }));
    vi.stubGlobal("sessionStorage", { getItem });
    expect(screens.map((screen) => render(screen))).toEqual(initial);
    getItem.mockImplementation(() => { throw new DOMException("Blocked", "SecurityError"); });
    expect(screens.map((screen) => render(screen))).toEqual(initial);
    expect(getItem).not.toHaveBeenCalled();
  });

  it("shows the failure return route's server status and only links to a confirmed purchase", () => {
    fixture.params = new URLSearchParams("orderId=order-1");
    const payment = {
      orderId: "order-1", purpose: "COLLECTION", targetId: "collection-1", amount: 500,
      orderName: null, paymentKey: null, approvedAt: null, purchaseId: null,
    } as const;
    const fail = createElement(CheckoutFailScreen);
    expect(render(fail, { ...payment, status: "APPROVING" })).toContain("아직 결제 확인 중");
    expect(render(fail, { ...payment, status: "FAILED" })).not.toContain("/purchases/42");
    expect(render(fail, { ...payment, status: "APPROVED", purchaseId: 42 })).toContain("/purchases/42");
  });

  it("offers the checkout button only when the server allows the purchase", () => {
    const screen = createElement(CheckoutScreen, { collectionId: "collection-1" });
    expect(render(screen)).not.toContain("구매하기");
    fixture.canPurchase = true;
    const html = render(screen);
    expect(html).toContain("구매하기");
    expect(html).toContain("콘텐츠를 열람하면 환불이 어렵습니다.");
  });
});
