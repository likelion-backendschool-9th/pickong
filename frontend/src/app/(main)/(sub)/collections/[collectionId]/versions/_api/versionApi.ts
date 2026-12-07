import { useQuery } from "@tanstack/react-query";
import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import type { CollectionVersionDetailDto, CollectionVersionDto } from "./dto";
import { toVersion, toVersionDetail } from "./mapper";

export type { CollectionVersion, CollectionVersionDetail, CollectionVersionPlace, VersionBusinessHours } from "./mapper";

/*
 * 판매 버전 목록 · 상세 (소유자 전용). 버전은 바뀌지 않지만 소유자만 볼 수 있어,
 * 다른 회원으로 바뀐 세션에 이전 응답이 보이지 않도록 화면을 떠나면 캐시를 버립니다(gcTime 0).
 */

const versionsKey = (collectionId: string) => ["collection-versions", collectionId] as const;

export function useCollectionVersions(collectionId: string) {
  return useQuery({
    queryKey: versionsKey(collectionId),
    queryFn: async ({ signal }) =>
      (await http.get<CollectionVersionDto[]>(`/collections/${encodeURIComponent(collectionId)}/versions`, { signal })).map(toVersion),
    gcTime: 0,
    retry: false,
  });
}

export function useCollectionVersion(collectionId: string, versionNo: string) {
  return useQuery({
    queryKey: [...versionsKey(collectionId), versionNo],
    queryFn: async ({ signal }) =>
      toVersionDetail(await http.get<CollectionVersionDetailDto>(
        `/collections/${encodeURIComponent(collectionId)}/versions/${encodeURIComponent(versionNo)}`, { signal })),
    gcTime: 0,
    retry: false,
  });
}

/** 없거나 볼 수 없는 컬렉션 · 없는 번호. 다시 시도해도 같아서 재시도 버튼을 두지 않습니다. */
export function isVersionMissing(error: unknown) {
  return error instanceof ApiError
    && (error.code === "COLLECTION_NOT_FOUND" || error.code === "COLLECTION_VERSION_NOT_FOUND");
}

/** 내 컬렉션이 아님 (구매자 포함). 구매자는 구매 내역에서 산 버전을 봅니다. */
export function isNotVersionOwner(error: unknown) {
  return error instanceof ApiError && error.code === "COLLECTION_VERSIONS_OWNER_ONLY";
}
