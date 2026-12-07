import { afterEach, describe, expect, it, vi } from "vitest";
import { http } from "@/shared/api/http";
import { collectionApi } from "./collectionApi";
import type { CollectionDetailDto } from "./dto";
import { toCollectionDetail } from "./mapper";

const dto: CollectionDetailDto = {
  id: "sample", owner: { id: "owner", username: "owner", nickname: "Owner", profileImageUrl: null },
  title: "Collection", description: null, coverImageUrl: null, visibility: "PUBLIC",
  pinColor: "GREEN", pinIcon: null, isListed: true, placeCount: 5, isMine: false,
  price: 500, isPurchased: false, isLocked: true, saleStatus: "PAUSED",
  canPurchase: false, places: [], lockedPlaceCount: 5,
};

afterEach(() => vi.restoreAllMocks());

describe("paid collection API", () => {
  it("keeps the server preview and nullable cover without promoting legacy purchase flags", () => {
    expect(toCollectionDetail(dto)).toMatchObject({
      saleStatus: "PAUSED", coverImageUrl: null, lockedPlaceCount: 5, places: [], canPurchase: false,
      isPurchased: false, purchaseId: null,
    });
    expect(toCollectionDetail({ ...dto, canPurchase: true, isPurchased: true }).canPurchase).toBe(true);
    expect(toCollectionDetail({ ...dto, isPurchased: true }).isPurchased).toBe(false);
    expect(toCollectionDetail({ ...dto, isPurchased: true, purchaseId: 15 })).toMatchObject({
      isPurchased: true, purchaseId: "15", canPurchase: false,
    });
    vi.stubEnv("NEXT_PUBLIC_TOSS_CLIENT_KEY", "test_ck_unit");
    expect(toCollectionDetail({ ...dto, saleStatus: "ON_SALE", canPurchase: true }).canPurchase).toBe(true);
    expect(toCollectionDetail({ ...dto, saleStatus: "ON_SALE", canPurchase: false, isMine: true }).canPurchase).toBe(false);
    vi.stubEnv("NEXT_PUBLIC_TOSS_CLIENT_KEY", "live_ck_unit");
    expect(toCollectionDetail({ ...dto, saleStatus: "ON_SALE", canPurchase: true }).canPurchase).toBe(true);
    vi.stubEnv("NEXT_PUBLIC_TOSS_CLIENT_KEY", "");
    expect(toCollectionDetail({ ...dto, saleStatus: "ON_SALE", canPurchase: true }).canPurchase).toBe(true);
  });

  it("forwards omitted, null and numeric prices distinctly in PUT", async () => {
    const put = vi.spyOn(http, "put").mockResolvedValue(dto);
    await collectionApi.update(dto.id, { title: "unchanged price" });
    await collectionApi.update(dto.id, { price: null, visibility: "PRIVATE" });
    await collectionApi.update(dto.id, { price: 50000 });
    await collectionApi.update(dto.id, { saleStatus: "ON_SALE" });
    expect(put.mock.calls).toEqual([
      ["/collections/sample", { title: "unchanged price" }],
      ["/collections/sample", { price: null, visibility: "PRIVATE" }],
      ["/collections/sample", { price: 50000 }],
      ["/collections/sample", { saleStatus: "ON_SALE" }],
    ]);
  });
});

describe("collectionApi.search (#372)", () => {
  it("통합 검색을 type=collection으로 부르고 목록 항목을 컬렉션으로 바꿈", async () => {
    const get = vi.spyOn(http, "get").mockResolvedValue({ type: "collection", items: [dto] });

    const result = await collectionApi.search("성수 카페");

    expect(get).toHaveBeenCalledWith("/search", { query: { q: "성수 카페", type: "collection" }, signal: undefined });
    expect(result).toHaveLength(1);
    expect(result[0]).toMatchObject({ id: "sample", title: "Collection", placeCount: 5 });
  });
});
