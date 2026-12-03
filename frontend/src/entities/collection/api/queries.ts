import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { collectionApi, type CollectionInput, type PaymentMethod } from "./collectionApi";

export const collectionKeys = {
  all: ["collections"] as const,
  mine: () => [...collectionKeys.all, "mine"] as const,
  byUser: (username: string) => [...collectionKeys.all, "user", username] as const,
  detail: (id: string) => [...collectionKeys.all, "detail", id] as const,
};

export const useMyCollections = (enabled = true) => useQuery({ queryKey: collectionKeys.mine(), queryFn: collectionApi.mine, enabled });
export const useUserCollections = (username: string) =>
  useQuery({ queryKey: collectionKeys.byUser(username), queryFn: () => collectionApi.byUser(username) });
export const useCollection = (id: string) =>
  useQuery({ queryKey: collectionKeys.detail(id), queryFn: () => collectionApi.get(id) });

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
    mutationFn: (input: Partial<CollectionInput> & { removePlaceIds?: string[] }) => collectionApi.update(id, input),
    onSuccess: () =>
      Promise.all([
        qc.invalidateQueries({ queryKey: collectionKeys.all }),
        qc.invalidateQueries({ queryKey: ["saved-places"] }),
      ]),
  });
}

/** 내 저장 장소를 컬렉션에 담습니다. 장소 수 · 표지가 바뀌므로 상세와 목록을 다시 불러옵니다. */
export function useAddCollectionPlaces(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (placeIds: string[]) => collectionApi.addPlaces(id, placeIds),
    onSuccess: () => qc.invalidateQueries({ queryKey: collectionKeys.all }),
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

/** 유료 컬렉션 구매: 성공하면 전체 장소가 담긴 상세로 바로 바꾸고 목록의 잠금 표시도 갱신합니다. */
export function usePurchaseCollection(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { method: PaymentMethod; amount: number }) => collectionApi.purchase(id, input),
    onSuccess: (detail) => {
      qc.setQueryData(collectionKeys.detail(id), detail);
      return qc.invalidateQueries({ queryKey: collectionKeys.all, predicate: (q) => q.queryKey[2] !== id });
    },
  });
}
