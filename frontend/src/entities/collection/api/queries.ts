import { useMutation, useQuery, useQueryClient, type UseQueryResult } from "@tanstack/react-query";
import { creatorKey, userApi } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";
import { collectionApi, type CollectionInput, type CollectionUpdateInput, type PaymentMethod } from "./collectionApi";

export const collectionKeys = {
  all: ["collections"] as const,
  mine: (viewerId?: string | null) => [...collectionKeys.all, "mine", viewerId] as const,
  byUser: (username: string, viewerId?: string | null) => [...collectionKeys.all, "user", username, viewerId] as const,
  detail: (id: string, viewerId?: string | null) => [...collectionKeys.all, "detail", id, viewerId] as const,
};

export function useMyCollections(enabled = true) {
  const viewer = useCollectionViewer(enabled);
  const query = useQuery({
    queryKey: collectionKeys.mine(viewer.data),
    queryFn: collectionApi.mine,
    enabled: enabled && viewer.isSuccess && !viewer.isFetching,
    refetchOnWindowFocus: true,
  });
  return scopedCollectionQuery(viewer, query);
}
// Validate the viewer before displaying a response cached for a previous session.
function useCollectionViewer(enabled = true) {
  return useQuery({
    queryKey: ["collection-viewer"],
    enabled,
    queryFn: async () => {
      try {
        return (await userApi.me()).id;
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) return null;
        throw error;
      }
    },
    staleTime: 0,
    gcTime: 0,
    refetchOnMount: "always",
    refetchOnWindowFocus: "always",
  });
}

export function useUserCollections(username: string) {
  const viewer = useCollectionViewer();
  const query = useQuery({
    queryKey: collectionKeys.byUser(username, viewer.data),
    queryFn: () => collectionApi.byUser(username),
    enabled: viewer.isSuccess && !viewer.isFetching,
    refetchOnWindowFocus: true,
  });
  return scopedCollectionQuery(viewer, query);
}

function scopedCollectionQuery<T>(viewer: ReturnType<typeof useCollectionViewer>, query: UseQueryResult<T, Error>) {
  return {
    ...query,
    data: viewer.isSuccess && !viewer.isFetching ? query.data : undefined,
    isPending: !viewer.isError && (viewer.isFetching || !viewer.isSuccess || query.isPending),
    isError: viewer.isError || query.isError,
    error: viewer.error ?? query.error,
    refetch: viewer.isError ? viewer.refetch : query.refetch,
  };
}

export function useCollection(id: string) {
  const viewer = useCollectionViewer();
  const query = useQuery({
    queryKey: collectionKeys.detail(id, viewer.data),
    queryFn: () => collectionApi.get(id),
    enabled: viewer.isSuccess && !viewer.isFetching,
    refetchOnWindowFocus: true,
  });
  if (viewer.isError) return { ...query, data: undefined, isPending: false, isError: true, error: viewer.error, isSignedIn: false };
  if (!viewer.isSuccess || viewer.isFetching) {
    return { ...query, data: undefined, isPending: true, isError: false, error: null, isSignedIn: false };
  }
  return { ...query, isSignedIn: viewer.data != null };
}

export function useCreateCollection() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: CollectionInput) => collectionApi.create(input),
    onSuccess: () => qc.invalidateQueries({ queryKey: collectionKeys.all }),
  });
}

export function useUpdateCollection(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: CollectionUpdateInput) => collectionApi.update(id, input),
    onError: (error) => {
      if (!(error instanceof ApiError)) return;
      if (error.code === "CREATOR_SELLING_NOT_ALLOWED") return qc.invalidateQueries({ queryKey: creatorKey });
      if (error.code === "COLLECTION_SALE_CONFLICT" || error.code === "COLLECTION_NOT_READY_FOR_SALE") {
        return qc.invalidateQueries({ queryKey: collectionKeys.all });
      }
    },
    onSuccess: () =>
      Promise.all([
        qc.invalidateQueries({ queryKey: collectionKeys.all }),
        qc.invalidateQueries({ queryKey: ["saved-places"] }),
      ]),
  });
}

/**
 * 내 저장 장소를 컬렉션에 담습니다. 장소 수 · 표지가 바뀌므로 상세와 목록을 다시 불러오고,
 * 저장 장소의 담긴 컬렉션(collectionIds)도 바뀌므로 저장 목록도 다시 불러옵니다 (#571).
 */
export function useAddCollectionPlaces(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (placeIds: string[]) => collectionApi.addPlaces(id, placeIds),
    onSuccess: () =>
      Promise.all([
        qc.invalidateQueries({ queryKey: collectionKeys.all }),
        qc.invalidateQueries({ queryKey: ["saved-places"] }),
      ]),
  });
}

/**
 * 컬렉션 장소 순서를 저장합니다. 표지(순서상 첫 사진)가 바뀔 수 있어 상세와 목록을 다시 불러오고,
 * 다시 불러온 뒤에 끝나므로 화면은 끝난 뒤 서버 순서를 그대로 보여 주면 됩니다.
 */
export function useReorderCollectionPlaces(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (placeIds: string[]) => collectionApi.reorderPlaces(id, placeIds),
    onSuccess: () => qc.invalidateQueries({ queryKey: collectionKeys.all }),
  });
}

/**
 * 내 컬렉션 순서를 저장합니다 (#585). 컬렉션 캐시를 모두 새로고침해
 * 컬렉션 탭 · 프로필 컬렉션 탭 · 지도 탭 컬렉션 칩이 같은 순서가 됩니다.
 */
export function useReorderCollections() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (collectionIds: string[]) => collectionApi.reorder(collectionIds),
    onSuccess: () => qc.invalidateQueries({ queryKey: collectionKeys.all }),
  });
}

/** 컬렉션만 삭제합니다. 저장한 장소는 내 지도에 남습니다. */
export function useDeleteCollection() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => collectionApi.remove(id),
    onSuccess: () =>
      Promise.all([
        qc.invalidateQueries({ queryKey: collectionKeys.all }),
        qc.invalidateQueries({ queryKey: ["saved-places"] }),
      ]),
  });
}

/** 유료 컬렉션 별점을 남기거나 바꿉니다. 목록과 상세의 평균 · 판매 수를 다시 불러옵니다. */
export function useRateCollection(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (score: number) => collectionApi.rate(id, score),
    onSuccess: () => qc.invalidateQueries({ queryKey: collectionKeys.all }),
  });
}

/** Checkout is currently unavailable; never replace cached access rights from a purchase response. */
export function usePurchaseCollection(id: string) {
  return useMutation({
    mutationFn: (input: { method: PaymentMethod; amount: number }) => collectionApi.purchase(id, input),
  });
}
