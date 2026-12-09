import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import type { SettlementPage, SettlementSale } from "@/shared/api/settlement";
import type { Amounts } from "../../_api/amounts";

export type SalesUnit = "DAY" | "WEEK" | "MONTH";

export function useCloseSettlement() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: { sellerUsername: string; period: string }) =>
      http.post<{ id: string } | undefined>("/admin/settlements/close", body),
    onSuccess: () => Promise.all([
      client.invalidateQueries({ queryKey: ["admin", "settlements"] }),
      client.invalidateQueries({ queryKey: ["admin", "stats"] }),
    ]),
  });
}

export interface CreatorSales {
  rows: (Amounts & { from: string; to: string })[];
  total: Amounts;
  hasNext: boolean;
  sales: SettlementPage<SettlementSale>;
}

export const useCreatorSales = (creatorId: string, unit: SalesUnit, page: number, salePage: number) =>
  useQuery({
    queryKey: ["admin", "settlements", "creator-sales", creatorId, unit, page, salePage],
    queryFn: () => http.get<CreatorSales>(`/admin/settlements/creators/${encodeURIComponent(creatorId)}/sales`, { query: { unit, page, salePage } }),
    retry: false,
  });
