import { useMutation, useQuery, useQueryClient, type UseQueryResult } from "@tanstack/react-query";
import { userApi } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";

/* 구매 내역. 상태는 백엔드의 ACTIVE · REFUNDED만 사용합니다. */

export type PurchaseStatus = "ACTIVE" | "REFUNDED";

export type RefundProcessingStatus = "REQUESTED" | "PROCESSING" | "CANCEL_UNKNOWN" | "REJECTED" | "COMPLETED";

export interface RefundInfo {
  processingStatus?: RefundProcessingStatus | null;
  status: "PAID" | "REFUND_REQUESTED" | "REFUNDED" | "REFUND_REJECTED";
  collection?: { title: string; coverImageUrl: string | null } | null;
  refundDeadline: string;
  refundable: boolean;
  settled?: boolean;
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
  refundInfo?: RefundInfo;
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
  refundInfo?: RefundInfo;
  mockRefund?: RefundInfo;
}

export interface PurchaseSnapshotPlace {
  position: number;
  name: string;
  address: string | null;
  category: string | null;
  /** 구매 당시 장소 사진. 원본 장소 사진이 바뀌거나 지워져도 그대로입니다 (#352). */
  imageUrl: string | null;
}

export interface PurchaseSnapshot {
  purchaseId: string;
  versionId: string;
  versionNo: number;
  title: string | null;
  description: string | null;
  firstViewedAt: string | null;
  placeCount: number;
  places: PurchaseSnapshotPlace[];
}

interface PurchaseSnapshotResponse {
  purchaseId: number | string;
  versionId: number | string;
  versionNo: number;
  title?: string | null;
  description?: string | null;
  firstViewedAt?: string | null;
  placeCount: number;
  places?: Array<{
    position: number;
    name: string;
    address?: string | null;
    category?: string | null;
    imageUrl?: string | null;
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
    ...((raw.refundInfo ?? raw.mockRefund) ? { refundInfo: raw.refundInfo ?? raw.mockRefund } : {}),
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
    placeCount: raw.placeCount,
    places: (raw.firstViewedAt ? raw.places ?? [] : [])
      .map((place) => ({
        position: place.position,
        name: place.name,
        address: place.address ?? null,
        category: place.category ?? null,
        imageUrl: place.imageUrl || null,
      }))
      .sort((a, b) => a.position - b.position),
  };
}

const purchaseViewerKey = ["purchase-viewer"] as const;
const viewerPurchasesKey = (viewerId: string | undefined) => [...purchasesKey, viewerId] as const;
const purchaseDetailKey = (viewerId: string | undefined, id: string) => [...viewerPurchasesKey(viewerId), id] as const;
const purchaseSnapshotKey = (viewerId: string | undefined, id: string) => [...purchaseDetailKey(viewerId, id), "snapshot"] as const;

function usePurchaseViewer() {
  return useQuery({
    queryKey: purchaseViewerKey,
    queryFn: async () => (await userApi.me()).id,
    gcTime: 0,
    staleTime: 0,
    refetchOnMount: "always",
    refetchOnWindowFocus: "always",
    retry: false,
  });
}

function verifiedPurchaseQuery<T>(query: UseQueryResult<T>, viewer: ReturnType<typeof usePurchaseViewer>) {
  if (viewer.isError) {
    return { ...query, data: undefined, isPending: false as const, isError: true as const, error: viewer.error, refetch: viewer.refetch };
  }
  if (viewer.isPending || viewer.isFetching) {
    return { ...query, data: undefined, isPending: true as const, isError: false as const };
  }
  return query;
}

export function usePurchases() {
  const viewer = usePurchaseViewer();
  const query = useQuery({
    queryKey: viewerPurchasesKey(viewer.data),
    enabled: viewer.isSuccess,
    queryFn: async ({ signal }) => (await http.get<PurchaseResponse[]>("/me/purchases", { signal })).map(toPurchase),
  });
  return verifiedPurchaseQuery(query, viewer);
}

export function usePurchase(id: string) {
  const viewer = usePurchaseViewer();
  const query = useQuery({
    queryKey: purchaseDetailKey(viewer.data, id),
    enabled: viewer.isSuccess,
    retry: false,
    queryFn: async ({ signal }) => toPurchase(await http.get<PurchaseResponse>(`/me/purchases/${id}`, { signal })),
  });
  return verifiedPurchaseQuery(query, viewer);
}

export function usePurchaseSnapshot(id: string, enabled: boolean) {
  const viewer = usePurchaseViewer();
  const query = useQuery({
    queryKey: purchaseSnapshotKey(viewer.data, id),
    enabled: enabled && viewer.isSuccess,
    retry: false,
    refetchOnMount: "always",
    refetchOnWindowFocus: "always",
    queryFn: async ({ signal }) => toSnapshot(await http.get<PurchaseSnapshotResponse>(`/me/purchases/${id}/snapshot`, { signal })),
  });
  const result = verifiedPurchaseQuery(query, viewer);
  return {
    ...result,
    data: query.isFetchedAfterMount && !query.isFetching && !result.isError ? result.data : undefined,
  };
}

export function useOpenPurchaseSnapshot(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const viewerId = qc.getQueryData<string>(purchaseViewerKey);
      if (!viewerId) throw new Error("로그인 정보를 확인할 수 없어요.");
      const snapshot = toSnapshot(await http.post<PurchaseSnapshotResponse>(`/me/purchases/${id}/snapshot/open`));
      const snapshotKey = purchaseSnapshotKey(viewerId, id);
      await qc.cancelQueries({ queryKey: snapshotKey });
      if (qc.getQueryData<string>(purchaseViewerKey) !== viewerId) return null;
      if (!snapshot.firstViewedAt) throw new Error("콘텐츠를 열지 못했어요.");

      const remember = (current: Purchase | undefined) => {
        if (current?.id !== id || current.status !== "ACTIVE") return current;
        return {
          ...current,
          firstViewedAt: snapshot.firstViewedAt,
          ...(current.refundInfo ? { refundInfo: { ...current.refundInfo, refundable: false } } : {}),
        };
      };
      qc.setQueryData<Purchase>(purchaseDetailKey(viewerId, id), remember);
      qc.setQueryData<Purchase[]>(viewerPurchasesKey(viewerId), (current) => current?.map((item) => remember(item) ?? item));
      qc.setQueryData(snapshotKey, snapshot);
      return snapshot;
    },
    onError: (error) => {
      if (isPurchaseMissing(error) || isSnapshotClosed(error) || isSnapshotHidden(error) || isRefundBlocked(error)) {
        return qc.invalidateQueries({ queryKey: purchasesKey });
      }
    },
  });
}

export function isSnapshotClosed(error: unknown) {
  return error instanceof ApiError && error.code === "PURCHASE_SNAPSHOT_CLOSED";
}

/** 관리자가 숨긴 컬렉션의 구매 콘텐츠 (403). 판매자 정지 · 탈퇴, 컬렉션 삭제 · 무료 전환 뒤에는 계속 열립니다. */
export function isSnapshotHidden(error: unknown) {
  return error instanceof ApiError && error.code === "PURCHASE_SNAPSHOT_HIDDEN";
}

export interface MemberRefund extends RefundInfo {
  id: string;
  amount: number;
  purchasedAt: string;
  firstViewedAt: string | null;
}

export function usePurchaseRefund(id: string) {
  const viewer = usePurchaseViewer();
  const query = useQuery({
    queryKey: [...purchaseDetailKey(viewer.data, id), "refund"],
    enabled: viewer.isSuccess,
    queryFn: ({ signal }) => http.get<MemberRefund>(`/purchases/${id}/refunds`, { signal }),
  });
  return verifiedPurchaseQuery(query, viewer);
}

export function useRequestRefund(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: { reason: string; detail: string }) => http.post<MemberRefund>(`/purchases/${id}/refunds`, input),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: purchasesKey }),
    onError: (error) => {
      if (isRefundBlocked(error)) return queryClient.invalidateQueries({ queryKey: purchasesKey });
    },
  });
}

export function isRefundBlocked(error: unknown) {
  return error instanceof ApiError && error.code === "REFUND_BLOCKED";
}

export function isPurchaseMissing(error: unknown) {
  return error instanceof ApiError && (error.isNotFound || error.code === "PURCHASE_NOT_FOUND");
}
