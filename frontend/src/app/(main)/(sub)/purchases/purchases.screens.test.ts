import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement, type ReactNode } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/shared/api/errors";
import { PurchasesScreen } from "./PurchasesScreen";
import { PurchaseDetailScreen } from "./[purchaseId]/PurchaseDetailScreen";
import { PurchaseSnapshotScreen } from "./[purchaseId]/snapshot/PurchaseSnapshotScreen";
import type { Purchase, PurchaseSnapshot } from "./_api/purchaseApi";

const state = vi.hoisted(() => ({
  list: { data: undefined as Purchase[] | undefined, isPending: true, isError: false, error: null as unknown, refetch: vi.fn() },
  detail: { data: undefined as Purchase | undefined, isPending: true, isError: false, error: null as unknown, refetch: vi.fn() },
  snapshot: { data: undefined as PurchaseSnapshot | undefined, isPending: false, isError: false, error: null as unknown, refetch: vi.fn() },
  snapshotEnabled: false,
  open: { mutateAsync: vi.fn(), isPending: false, isError: false, error: null as unknown },
  click: undefined as (() => Promise<void>) | undefined,
  push: vi.fn(),
}));

vi.mock("next/link", () => ({
  default: ({ href, children, ...rest }: { href: string; children?: ReactNode }) => createElement("a", { href, ...rest }, children),
}));
vi.mock("next/navigation", () => ({ useRouter: () => ({ back: vi.fn(), push: state.push }) }));
vi.mock("@/shared/ui/Button", async (importOriginal) => ({
  ...await importOriginal<typeof import("@/shared/ui/Button")>(),
  Button: ({ onClick, children }: { onClick: () => Promise<void>; children: ReactNode }) => {
    state.click = onClick;
    return createElement("button", {}, children);
  },
}));
vi.mock("./_api/purchaseApi", () => ({
  usePurchases: () => state.list,
  usePurchase: () => state.detail,
  useOpenPurchaseSnapshot: () => state.open,
  usePurchaseSnapshot: (_id: string, enabled: boolean) => {
    state.snapshotEnabled = enabled;
    return state.snapshot;
  },
  isRefundBlocked: (error: unknown) => error instanceof ApiError && error.code === "REFUND_BLOCKED",
  isPurchaseMissing: (error: unknown) => error instanceof ApiError && error.code === "PURCHASE_NOT_FOUND",
  isSnapshotClosed: (error: unknown) => error instanceof ApiError && error.code === "PURCHASE_SNAPSHOT_CLOSED",
  isSnapshotHidden: (error: unknown) => error instanceof ApiError && error.code === "PURCHASE_SNAPSHOT_HIDDEN",
}));

const active: Purchase = {
  id: "15",
  collectionId: "22222222-2222-2222-2222-222222222222",
  title: "구매 당시 제목",
  sellerId: "9",
  amount: 1900,
  status: "ACTIVE",
  firstViewedAt: null,
  purchasedAt: "2026-12-04T01:00:00Z",
};

function markup(node: ReturnType<typeof createElement>) {
  const client = new QueryClient();
  return renderToStaticMarkup(createElement(QueryClientProvider, { client }, node));
}

beforeEach(() => {
  state.list = { data: undefined, isPending: true, isError: false, error: null, refetch: vi.fn() };
  state.detail = { data: undefined, isPending: true, isError: false, error: null, refetch: vi.fn() };
  state.snapshot = { data: undefined, isPending: false, isError: false, error: null, refetch: vi.fn() };
  state.snapshotEnabled = false;
  state.open = { mutateAsync: vi.fn(), isPending: false, isError: false, error: null };
  state.click = undefined;
  state.push.mockClear();
});

describe("구매 내역 화면", () => {
  it("로딩 중에는 목록을 그리지 않는다", () => {
    expect(markup(createElement(PurchasesScreen))).not.toContain("구매 당시 제목");
  });

  it("빈 목록을 보여 준다", () => {
    state.list = { ...state.list, data: [], isPending: false };
    expect(markup(createElement(PurchasesScreen))).toContain("구매한 컬렉션이 없어요");
  });

  it("오류를 보여 준다", () => {
    state.list = { ...state.list, isPending: false, isError: true, error: new ApiError(500, "INTERNAL", "목록을 불러오지 못했어요") };
    expect(markup(createElement(PurchasesScreen))).toContain("목록을 불러오지 못했어요");
  });

  it("구매 완료와 환불 완료를 구분하고 상세로 이동한다", () => {
    state.list = {
      ...state.list,
      isPending: false,
      data: [active, { ...active, id: "16", title: "환불된 컬렉션", status: "REFUNDED" }],
    };
    const html = markup(createElement(PurchasesScreen));
    expect(html).toContain("구매 완료");
    expect(html).toContain("환불 완료");
    expect(html).toContain("구매 당시 제목");
    expect(html).toContain('href="/purchases/15"');
    expect(html).not.toContain("환불 신청");
    expect(html).not.toContain("/collections/");
  });
});

describe("구매 상세와 스냅샷", () => {
  it("미열람 상세 진입에는 열람을 요청하지 않고 명시적 클릭만 처리한다", async () => {
    state.detail = { ...state.detail, isPending: false, data: active };
    state.open.mutateAsync.mockResolvedValue({ purchaseId: "15" });
    const html = markup(createElement(PurchaseDetailScreen, { purchaseId: "15" }));
    expect(html).toContain("열람하면 환불이 어려워요. 열람 전 7일 안에는 환불을 신청할 수 있어요");
    expect(html).toContain("구매 콘텐츠 열기");
    expect(state.open.mutateAsync).not.toHaveBeenCalled();
    await Promise.all([state.click?.(), state.click?.()]);
    expect(state.open.mutateAsync).toHaveBeenCalledTimes(1);
    expect(state.push).toHaveBeenCalledExactlyOnceWith("/purchases/15/snapshot");
  });

  it("열기 실패 시 이동하지 않고 오류를 보여 준다", async () => {
    state.detail = { ...state.detail, isPending: false, data: active };
    const error = new ApiError(500, "INTERNAL", "열람에 실패했어요");
    state.open = { ...state.open, isError: true, error };
    state.open.mutateAsync.mockRejectedValue(error);
    expect(markup(createElement(PurchaseDetailScreen, { purchaseId: "15" }))).toContain("열람에 실패했어요");
    await state.click?.();
    expect(state.push).not.toHaveBeenCalled();
  });

  it("이미 열람한 구매는 스냅샷으로 직접 연결한다", () => {
    state.detail = { ...state.detail, isPending: false, data: { ...active, firstViewedAt: "2026-12-04T02:00:00Z" } };
    const html = markup(createElement(PurchaseDetailScreen, { purchaseId: "15" }));
    expect(html).toContain("구매 번호 15");
    expect(html).toContain("구매 콘텐츠 보기");
    expect(html).toContain('href="/purchases/15/snapshot"');
  });

  it("환불된 구매는 콘텐츠 버튼을 보여 주지 않는다", () => {
    state.detail = { ...state.detail, isPending: false, data: { ...active, status: "REFUNDED" } };
    const html = markup(createElement(PurchaseDetailScreen, { purchaseId: "15" }));
    expect(html).toContain("환불된 구매는 콘텐츠를 볼 수 없어요");
    expect(html).not.toContain("구매 콘텐츠 보기");
  });

  it("없는 구매는 찾을 수 없음으로 보여 준다", () => {
    state.detail = { ...state.detail, isPending: false, isError: true, error: new ApiError(404, "PURCHASE_NOT_FOUND", "없음") };
    expect(markup(createElement(PurchaseDetailScreen, { purchaseId: "9" }))).toContain("구매 내역을 찾을 수 없어요");
  });

  it("스냅샷의 장소 이름 · 주소와 구매 당시 사진을 보여 준다", () => {
    state.detail = { ...state.detail, isPending: false, data: active };
    state.snapshot = {
      ...state.snapshot,
      data: {
        purchaseId: "15",
        versionId: "8",
        versionNo: 1,
        title: "구매 당시 제목",
        description: "당시 설명",
        firstViewedAt: "2026-12-04T02:00:00Z",
        placeCount: 1,
        places: [
          { position: 0, name: "카페", address: "서울", category: "CAFE", imageUrl: "https://cdn.example/cafe.jpg" },
          { position: 1, name: "공원", address: null, category: "PARK", imageUrl: null },
        ],
      },
    };
    const html = markup(createElement(PurchaseSnapshotScreen, { purchaseId: "15" }));
    expect(state.snapshotEnabled).toBe(true);
    expect(html).toContain("당시 설명");
    expect(html).toContain("카페");
    expect(html).toContain("서울");
    expect(html).toContain("cdn.example");
    expect(html.match(/<img/g)).toHaveLength(1);
    expect(html).not.toMatch(/\b(lat|lng)\b/);
  });

  it("미열람 스냅샷은 장소 수와 상세 링크만 보여 준다", () => {
    state.detail = { ...state.detail, isPending: false, data: active };
    state.snapshot = {
      ...state.snapshot,
      data: {
        purchaseId: "15", versionId: "8", versionNo: 1, title: "구매 당시 제목", description: "당시 설명",
        firstViewedAt: null, placeCount: 1,
        places: [{ position: 0, name: "잠긴 장소", address: null, category: "CAFE", imageUrl: null }],
      },
    };
    const html = markup(createElement(PurchaseSnapshotScreen, { purchaseId: "15" }));
    expect(html).toContain("장소 1개");
    expect(html).toContain('href="/purchases/15"');
    expect(html).not.toContain("잠긴 장소");
    expect(state.open.mutateAsync).not.toHaveBeenCalled();
  });

  it("환불된 구매는 스냅샷을 요청하지 않는다", () => {
    state.detail = { ...state.detail, isPending: false, data: { ...active, status: "REFUNDED" } };
    const html = markup(createElement(PurchaseSnapshotScreen, { purchaseId: "15" }));
    expect(state.snapshotEnabled).toBe(false);
    expect(html).toContain("환불된 구매는 콘텐츠를 볼 수 없어요");
  });
  it("관리자가 숨긴 컬렉션은 다시 시도 없이 안내만 보여 준다", () => {
    state.detail = { ...state.detail, isPending: false, data: active };
    state.snapshot = {
      ...state.snapshot,
      isError: true,
      error: new ApiError(403, "PURCHASE_SNAPSHOT_HIDDEN", "숨김"),
    };
    const html = markup(createElement(PurchaseSnapshotScreen, { purchaseId: "15" }));
    expect(html).toContain("운영 정책에 따라 지금은 볼 수 없는 컬렉션이에요");
    expect(html).not.toContain("다시 시도");
  });

  it("취소 결과 확인 중에는 상세와 스냅샷에서 콘텐츠를 제공하지 않는다", () => {
    state.detail = { ...state.detail, isPending: false, data: { ...active, refundInfo: {
      status: "REFUND_REQUESTED", processingStatus: "CANCEL_UNKNOWN", refundable: false,
      refundDeadline: "2026-12-08T12:00:00Z", refund: null,
    } } };
    const detail = markup(createElement(PurchaseDetailScreen, { purchaseId: "15" }));
    expect(detail).toContain("결제 취소 결과 확인 중");
    expect(detail).not.toContain("구매 콘텐츠 열기");
    const snapshot = markup(createElement(PurchaseSnapshotScreen, { purchaseId: "15" }));
    expect(snapshot).toContain("환불을 확인하는 동안");
    expect(state.snapshotEnabled).toBe(false);
  });

});
