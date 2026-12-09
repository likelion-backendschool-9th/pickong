import { describe, expect, it } from "vitest";
import { adminRatingText, adminSalesText, paidRatingText, paidSalesText } from "./collectionCommerce";

describe("유료 컬렉션 별점 · 판매 수 문구", () => {
  it("점수가 없으면 별점 없음이고, 있으면 소수 한 자리", () => {
    expect(paidRatingText(null, 0)).toBe("별점 없음");
    expect(paidRatingText(4, 1)).toBe("별점 4.0 (1)");
    expect(paidRatingText(4.5, 2)).toBe("별점 4.5 (2)");
    expect(paidSalesText(0)).toBe("판매 0");
    expect(paidSalesText(12)).toBe("판매 12");
  });

  it("관리자는 무료 컬렉션에 판매와 별점을 비워 둔다", () => {
    expect(adminSalesText(null, 0)).toBe("—");
    expect(adminRatingText(null, null, 0)).toBe("—");
    expect(adminSalesText(1900, 0)).toBe("0건");
    expect(adminRatingText(1900, null, 0)).toBe("없음");
    expect(adminRatingText(1900, 3.5, 4)).toBe("3.5 (4)");
  });
});
