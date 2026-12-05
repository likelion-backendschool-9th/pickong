import { useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import type { Amounts } from "../../sales/_api/salesApi";

export type SalesUnit = "DAY" | "WEEK" | "MONTH";

/**
 * 크리에이터별 판매 집계 계약 (#445, 백엔드 연결 전)
 * GET /admin/settlements/creators/{creatorId}/sales?unit=DAY|WEEK|MONTH
 * - 금액 계산 규칙은 매출 계약(sales/_api/salesApi.ts)과 같음. 이 크리에이터의 컬렉션만 셈
 * - rows는 거래가 있는 구간만 최신순 최대 100줄. 날짜는 한국 시간, 주는 월요일에 시작
 * - total은 줄 수와 관계없이 전체 기간의 합
 * - 어떤 관리자 role이 볼 수 있는지는 서버에서 정함 (매출 화면은 최고 관리자만)
 */
export interface CreatorSales {
  rows: (Amounts & { from: string; to: string })[];
  total: Amounts;
}

export const useCreatorSales = (creatorId: string, unit: SalesUnit) =>
  useQuery({
    queryKey: ["admin", "settlements", "creator-sales", creatorId, unit],
    queryFn: () => http.get<CreatorSales>(`/admin/settlements/creators/${encodeURIComponent(creatorId)}/sales`, { query: { unit } }),
    retry: false,
  });
