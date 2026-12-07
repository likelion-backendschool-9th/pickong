import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, it, vi } from "vitest";
import { PayoutAccountScreen } from "./PayoutAccountScreen";

vi.mock("next/navigation", () => ({ useRouter: () => ({ replace: vi.fn() }) }));
vi.mock("@/shared/ui/Toast", () => ({ useToast: () => vi.fn() }));
vi.mock("../_api/creatorApi", () => ({
  useCreator: () => ({ data: { status: "SUSPENDED", account: null } }),
  useSavePayoutAccount: () => ({ mutate: vi.fn() }),
}));

it("정지된 크리에이터에게도 계좌 등록 화면을 표시한다", () => {
  expect(renderToStaticMarkup(createElement(PayoutAccountScreen))).toContain("계좌를 등록해 주세요");
});
