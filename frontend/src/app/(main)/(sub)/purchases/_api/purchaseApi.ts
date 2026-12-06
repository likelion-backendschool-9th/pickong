import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";

/* 구매 내역. 상태는 백엔드의 ACTIVE · REFUNDED만 사용합니다. */

export type PurchaseStatus = "ACTIVE" | "REFUNDED";

export interface MockRefundInfo {
  status: "PAID" | "REFUND_REQUESTED" | "REFUNDED" | "REFUND_REJECTED";
  collection: { title: string; coverImageUrl: string | null } | null;
  refundDeadline: string;
  refundable: boolean;
  refund: { reason: string; detail: string; requestedAt: string; processedAt: string | null; rejectReason: string | null } | null;
}

export interface Purchase {
  id: string;
  collectionId: string | null;
  title: string | null;
  sellerId: string | null;
  amount: number;
  status: PurchaseStatus;
  firstViewedAt: string | null;
  purchasedAt: string;
  feeRate?: number;
  feeAmount?: number;
  mockRefund?: MockRefundInfo;
}

interface PurchaseResponse {
  id: number | string;
  collectionId?: string | null;
  title?: string | null;
  sellerId?: number | string | null;
  amount: number;
  status: PurchaseStatus;
  firstViewedAt?: string | null;
  purchasedAt: string;
  feeRate?: number;
  feeAmount?: number;
  mockRefund?: MockRefundInfo;
}

export interface PurchaseSnapshotPlace {
  position: number;
  name: string;
  address: string | null;
  category: string | null;
}

export interface PurchaseSnapshot {
  purchaseId: string;
  versionId: string;
  versionNo: number;
  title: string | null;
  description: string | null;
  firstViewedAt: string | null;
  places: PurchaseSnapshotPlace[];
}

interface PurchaseSnapshotResponse {
  purchaseId: number | string;
  versionId: number | string;
  versionNo: number;
  title?: string | null;
  description?: string | null;
  firstViewedAt?: string | null;
  places?: Array<{
    position: number;
    name: string;
    address?: string | null;
    category?: string | null;
  }>;
}

export const purchasesKey = ["me", "purchases"] as const;

export function toPurchase(raw: PurchaseResponse): Purchase {
  return {
    id: String(raw.id),
    collectionId: raw.collectionId ?? null,
    title: raw.title ?? null,
    sellerId: raw.sellerId == null ? null : String(raw.sellerId),
    amount: raw.amount,
    status: raw.status,
    firstViewedAt: raw.firstViewedAt ?? null,
    purchasedAt: raw.purchasedAt,
    ...(raw.feeRate !== undefined ? { feeRate: raw.feeRate } : {}),
    ...(raw.feeAmount !== undefined ? { feeAmount: raw.feeAmount } : {}),
    ...(raw.mockRefund ? { mockRefund: raw.mockRefund } : {}),
  };
}

export function toSnapshot(raw: PurchaseSnapshotResponse): PurchaseSnapshot {
  return {
    purchaseId: String(raw.purchaseId),
    versionId: String(raw.versionId),
    versionNo: raw.versionNo,
    title: raw.title ?? null,
    description: raw.description ?? null,
    firstViewedAt: raw.firstViewedAt ?? null,
    places: (raw.places ?? [])
      .map((place) => ({
        position: place.position,
        name: place.name,
        address: place.address ?? null,
        category: place.category ?? null,
      }))
      .sort((a, b) => a.position - b.position),
  };
}

export const usePurchases = () =>
  useQuery({
    queryKey: purchasesKey,
    queryFn: async () => (await http.get<PurchaseResponse[]>("/me/purchases")).map(toPurchase),
  });

export const usePurchase = (id: string) =>
  useQuery({
    queryKey: [...purchasesKey, id],
    queryFn: async () => toPurchase(await http.get<PurchaseResponse>(`/me/purchases/${id}`)),
  });

/** 콘텐츠 화면을 열 때 조회(GET) 뒤 최초 열람(POST)을 기록합니다. GET은 열람 시각을 바꾸지 않습니다. */
export function usePurchaseSnapshot(id: string, enabled: boolean) {
  const qc = useQueryClient();
  return useQuery({
    queryKey: [...purchasesKey, id, "snapshot"],
    enabled,
    retry: false,
    queryFn: async () => {
      const read = toSnapshot(await http.get<PurchaseSnapshotResponse>(`/me/purchases/${id}/snapshot`));
      const opened = toSnapshot(await http.post<PurchaseSnapshotResponse>(`/me/purchases/${id}/snapshot/open`));
      const snapshot = { ...read, firstViewedAt: opened.firstViewedAt };
      const remember = (current: Purchase | undefined) =>
        current && current.id === id ? { ...current, firstViewedAt: snapshot.firstViewedAt } : current;
      qc.setQueryData<Purchase>([...purchasesKey, id], remember);
      qc.setQueryData<Purchase[]>(purchasesKey, (current) => current?.map((item) => remember(item) ?? item));
      return snapshot;
    },
  });
}

export function isSnapshotClosed(error: unknown) {
  return error instanceof ApiError && error.code === "PURCHASE_SNAPSHOT_CLOSED";
}

export function useRequestRefund(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: { reason: string; detail: string }) => http.post(`/purchases/${id}/refunds`, input),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: purchasesKey }),
  });
}

export function isPurchaseMissing(error: unknown) {
  return error instanceof ApiError && (error.isNotFound || error.code === "PURCHASE_NOT_FOUND");
}
