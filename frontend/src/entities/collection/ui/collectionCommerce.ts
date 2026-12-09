/** 유료 컬렉션 카드·상세에 보여 줄 별점 문구. 점수가 없으면 "별점 없음". */
export function paidRatingText(ratingAverage: number | null, ratingCount: number): string {
  if (ratingCount <= 0 || ratingAverage == null || Number.isNaN(ratingAverage)) return "별점 없음";
  return `별점 ${ratingAverage.toFixed(1)} (${ratingCount.toLocaleString("ko-KR")})`;
}

/** 환불되지 않은 구매 수. */
export function paidSalesText(salesCount: number): string {
  return `판매 ${salesCount.toLocaleString("ko-KR")}`;
}

/** 관리자 표. 무료 컬렉션은 별점·판매를 보여 주지 않음. */
export function adminSalesText(price: number | null, salesCount: number): string {
  return price === null ? "—" : `${salesCount.toLocaleString("ko-KR")}건`;
}

export function adminRatingText(price: number | null, ratingAverage: number | null, ratingCount: number): string {
  if (price === null) return "—";
  if (ratingCount <= 0 || ratingAverage == null || Number.isNaN(ratingAverage)) return "없음";
  return `${ratingAverage.toFixed(1)} (${ratingCount.toLocaleString("ko-KR")})`;
}
