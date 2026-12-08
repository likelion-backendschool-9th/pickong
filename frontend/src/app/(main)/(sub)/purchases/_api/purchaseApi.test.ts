import { QueryClient } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { toPurchase, toSnapshot, useOpenPurchaseSnapshot, usePurchaseSnapshot, usePurchaseRefund, useRequestRefund } from "./purchaseApi";

const hooks = vi.hoisted(() => ({
  query: vi.fn(),
  post: vi.fn(),
  get: vi.fn(),
}));
const client = new QueryClient();
vi.mock("@tanstack/react-query", async (original) => ({
  ...await original<typeof import("@tanstack/react-query")>(),
  useQuery: (options: unknown) => hooks.query(options),
  useQueryClient: () => client,
  useMutation: ({ mutationFn }: { mutationFn: () => Promise<unknown> }) => ({ mutateAsync: mutationFn }),
}));
vi.mock("@/shared/api/http", () => ({ http: { get: hooks.get, post: hooks.post } }));

describe("구매 API 매핑", () => {
  it("백엔드 구매 응답을 화면 값으로 맞춘다", () => {
    expect(
      toPurchase({
        id: 15,
        collectionId: "22222222-2222-2222-2222-222222222222",
        title: "구매 당시 제목",
        sellerId: 9,
        amount: 1900,
        status: "ACTIVE",
        purchasedAt: "2026-12-04T10:00:00Z",
      }),
    ).toEqual({
      id: "15",
      collectionId: "22222222-2222-2222-2222-222222222222",
      title: "구매 당시 제목",
      sellerId: "9",
      amount: 1900,
      status: "ACTIVE",
      firstViewedAt: null,
      purchasedAt: "2026-12-04T10:00:00Z",
    });
  });

  it("없는 제목과 판매자 식별자는 비워 둔다", () => {
    expect(toPurchase({ id: "pur-1", amount: 500, status: "REFUNDED", purchasedAt: "2026-12-01T00:00:00Z" })).toMatchObject({
      title: null,
      sellerId: null,
      collectionId: null,
      status: "REFUNDED",
    });
  });

  it("스냅샷 장소는 순서와 구매 당시 사진만 남기고 좌표는 받지 않는다", () => {
    const snapshot = toSnapshot({
      purchaseId: 3,
      versionId: 8,
      versionNo: 2,
      title: "당시 제목",
      description: null,
      firstViewedAt: "2026-12-04T10:00:00Z",
      placeCount: 2,
      places: [
        { position: 1, name: "공원", address: "부산", category: "PARK", imageUrl: "https://cdn.example/park.jpg" },
        { position: 0, name: "카페", address: null, imageUrl: "" },
      ],
    });
    expect(snapshot.places.map((place) => place.name)).toEqual(["카페", "공원"]);
    expect(snapshot.places[0]).toEqual({ position: 0, name: "카페", address: null, category: null, imageUrl: null });
    expect(snapshot.places[1].imageUrl).toBe("https://cdn.example/park.jpg");
    expect(JSON.stringify(snapshot)).not.toMatch(/lat|lng/i);
  });
});

describe("구매 콘텐츠 열람", () => {
  const firstViewedAt = "2026-12-04T10:00:00Z";
  const detailKey = ["me", "purchases", "buyer-a", "15"];
  const listKey = detailKey.slice(0, -1);
  const snapshotKey = [...detailKey, "snapshot"];
  const viewerKey = ["purchase-viewer"];
  const metadata = { purchaseId: 15, versionId: 8, versionNo: 1, placeCount: 1, firstViewedAt: null };
  const opened = { ...metadata, firstViewedAt, places: [{ position: 0, name: "카페" }] };
  const viewer = { data: "buyer-a", isPending: false, isError: false, isFetching: false, isSuccess: true };

  beforeEach(() => {
    client.clear();
    vi.resetAllMocks();
    client.setQueryData(viewerKey, viewer.data);
  });

  it("직접 진입과 재진입에서 서버 GET만 호출한다", async () => {
    hooks.query.mockImplementation(({ queryKey }) => queryKey[0] === "purchase-viewer" ? viewer : {});
    hooks.get.mockResolvedValue(metadata);
    function SnapshotRoute() {
      usePurchaseSnapshot("15", true);
      return null;
    }
    for (let visit = 0; visit < 2; visit++) {
      renderToStaticMarkup(createElement(SnapshotRoute));
      const { queryFn } = hooks.query.mock.lastCall?.[0];
      expect(await queryFn({})).toMatchObject({ placeCount: 1, firstViewedAt: null, places: [] });
    }
    expect(hooks.get.mock.calls).toEqual([
      ["/me/purchases/15/snapshot", {}],
      ["/me/purchases/15/snapshot", {}],
    ]);
    expect(hooks.post).not.toHaveBeenCalled();
  });

  it("명시적 열람 결과로 현재 구매자의 구매 상세·목록·스냅샷 캐시를 갱신한다", async () => {
    const purchase = toPurchase({ id: 15, amount: 500, status: "ACTIVE", purchasedAt: firstViewedAt });
    client.setQueryData(detailKey, purchase);
    client.setQueryData(listKey, [purchase]);
    hooks.post.mockResolvedValue(opened);
    await useOpenPurchaseSnapshot("15").mutateAsync();
    expect(hooks.post).toHaveBeenCalledExactlyOnceWith("/me/purchases/15/snapshot/open");
    expect(client.getQueryData(detailKey)).toMatchObject({ firstViewedAt });
    expect(client.getQueryData(listKey)).toMatchObject([{ firstViewedAt }]);
    expect(client.getQueryData(snapshotKey)).toMatchObject({ firstViewedAt, places: [{ name: "카페" }] });
  });

  it("권한 재확인 전과 거절 후에는 이전 스냅샷을 내보내지 않는다", () => {
    let snapshot = { data: toSnapshot(opened), isFetching: true, isFetchedAfterMount: false, isError: false };
    hooks.query.mockImplementation(({ queryKey }) => queryKey[0] === "purchase-viewer" ? viewer : snapshot);
    expect(usePurchaseSnapshot("15", true).data).toBeUndefined();
    snapshot = { ...snapshot, isFetching: false, isFetchedAfterMount: true, isError: true };
    expect(usePurchaseSnapshot("15", true).data).toBeUndefined();
  });

  it("열람 응답 전 구매자가 바뀌면 이전 구매자의 응답을 캐시에 저장하지 않는다", async () => {
    hooks.post.mockImplementation(async () => {
      client.setQueryData(viewerKey, "buyer-b");
      return opened;
    });
    await expect(useOpenPurchaseSnapshot("15").mutateAsync()).resolves.toBeNull();
    expect(client.getQueryData(snapshotKey)).toBeUndefined();
    expect(client.getQueryData(["me", "purchases", "buyer-b", "15", "snapshot"])).toBeUndefined();
  });
  it("회원 환불 신청과 조회가 같은 실제 API 계약을 사용한다", async () => {
    const info = { id: "15", status: "PAID", refundable: true, refund: null };
    hooks.query.mockImplementation(({ queryKey }) => queryKey[0] === "purchase-viewer" ? viewer : {});
    hooks.get.mockResolvedValue(info);
    hooks.post.mockResolvedValue({ ...info, status: "REFUND_REQUESTED", processingStatus: "REQUESTED" });

    usePurchaseRefund("15");
    const { queryFn } = hooks.query.mock.lastCall?.[0];
    expect(await queryFn({})).toMatchObject({ refund: null, refundable: true });
    expect(hooks.get).toHaveBeenCalledWith("/purchases/15/refunds", { signal: undefined });
    expect(await useRequestRefund("15").mutateAsync({ reason: "ETC", detail: "신청 사유" }))
      .toMatchObject({ processingStatus: "REQUESTED" });
    expect(hooks.post).toHaveBeenCalledWith("/purchases/15/refunds", { reason: "ETC", detail: "신청 사유" });
  });

});
