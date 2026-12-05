import { describe, expect, it } from "vitest";
import { toPurchase, toSnapshot } from "./purchaseApi";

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

  it("스냅샷 장소는 순서만 남기고 좌표나 사진은 받지 않는다", () => {
    const snapshot = toSnapshot({
      purchaseId: 3,
      versionId: 8,
      versionNo: 2,
      title: "당시 제목",
      description: null,
      places: [
        { position: 1, name: "공원", address: "부산", category: "PARK" },
        { position: 0, name: "카페", address: null },
      ],
    });
    expect(snapshot.places.map((place) => place.name)).toEqual(["카페", "공원"]);
    expect(snapshot.places[0]).toEqual({ position: 0, name: "카페", address: null, category: null });
    expect(JSON.stringify(snapshot)).not.toMatch(/lat|lng|photo|image/i);
  });
});
