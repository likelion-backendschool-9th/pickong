import { useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

export type CollectionFilter = "ALL" | "PAID" | "FREE" | "HIDDEN" | "SALE_STOPPED";

export interface AdminCollection {
  id: string;
  title: string;
  owner: string | null;
  visibility: "PUBLIC" | "FOLLOWERS" | "PRIVATE";
  price: number | null;
  hidden: boolean;
  saleEnabled: boolean;
  placeCount: number;
  purchaseCount: number;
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
