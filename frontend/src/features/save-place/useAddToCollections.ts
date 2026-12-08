import { useMutation, useQueryClient } from "@tanstack/react-query";
import { collectionApi, collectionKeys } from "@/entities/collection";
import { placeKeys, savedPlaceApi } from "@/entities/place";
import { collectionPlaceIds } from "./model";

export interface AddToCollectionsInput {
  /** 화면이 가진 장소 id. 남의 장소를 가져와 저장했으면 원래 id여도 됩니다 */
  placeIds: string[];
  collectionIds: string[];
}

/**
 * 내 지도에 저장한 장소를 고른 컬렉션들에 담습니다 (#548). 컬렉션 상세의 장소 담기와 같은 API(POST /collections/{id}/items)입니다.
 * 저장 직후에 부르므로 저장 목록을 새로 받아 원래 장소 id를 내 복제본 id로 바꿉니다(#509).
 * 이미 담긴 장소는 서버가 건너뛰므로 다시 눌러도 결과가 같습니다. 컬렉션 하나라도 실패하면 그 오류를 돌려줍니다.
 */
export function useAddToCollections() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ placeIds, collectionIds }: AddToCollectionsInput) => {
      const saved = await qc.fetchQuery({ queryKey: placeKeys.saved(), queryFn: savedPlaceApi.list, staleTime: 0 });
      const ids = collectionPlaceIds(saved, placeIds);
      const results = await Promise.allSettled(collectionIds.map((id) => collectionApi.addPlaces(id, ids)));
      const failed = results.find((r): r is PromiseRejectedResult => r.status === "rejected");
      if (failed) throw failed.reason;
    },
    onSettled: () =>
      Promise.all([
        qc.invalidateQueries({ queryKey: collectionKeys.all }),
        qc.invalidateQueries({ queryKey: placeKeys.saved() }),
      ]),
  });
}
