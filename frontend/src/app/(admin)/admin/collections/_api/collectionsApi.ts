import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

export type CollectionFilter = "ALL" | "PAID" | "FREE" | "HIDDEN" | "SALE_STOPPED";
export type CollectionAction = "HIDE" | "RESTORE" | "BLOCK_SALE" | "UNBLOCK_SALE";

export interface AdminCollection {
  id: string;
  title: string;
  owner: string | null;
  visibility: "PUBLIC" | "FOLLOWERS" | "PRIVATE";
  price: number | null;
  hidden: boolean;
  saleEnabled: boolean;
  saleBlocked: boolean;
  placeCount: number;
  /** 환불된 구매를 포함한 구매 건수 */
  purchaseCount: number;
  /** 환불되지 않은 판매 수 */
  salesCount: number;
  ratingAverage: number | null;
  ratingCount: number;
  createdAt: string;
}

interface CollectionPage {
  items: AdminCollection[];
  hasMore: boolean;
}

interface CollectionDetail {
  collection: AdminCollection;
  description: string | null;
  places: { id: string; name: string }[];
  reports: { id: string; reason: string; status: "PENDING" | "RESOLVED"; createdAt: string }[];
  pendingRefundCount: number;
  netSales: number | null;
}

const key = ["admin", "collections"] as const;
const path = "/admin/collections";

export const useAdminCollections = (filter: CollectionFilter, q: string, page: number) =>
  useQuery({
    queryKey: [...key, "list", filter, q, page],
    queryFn: () => http.get<CollectionPage>(path, { query: { filter, q, page } }),
    retry: false,
  });

export const useAdminCollection = (id: string) =>
  useQuery({
    queryKey: [...key, "detail", id],
    queryFn: () => http.get<CollectionDetail>(`${path}/${encodeURIComponent(id)}`),
    retry: false,
  });

export function useAdminCollectionAction(id: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: { action: CollectionAction; reason: string }) =>
      http.patch<void>(`${path}/${encodeURIComponent(id)}`, body),
    onSuccess: () => client.invalidateQueries({ queryKey: key }),
  });
}
