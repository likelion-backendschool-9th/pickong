import { http } from "@/shared/api/http";
import type { Visibility } from "@/shared/config/visibility";
import type { CollectionSaleStatus, PinColor } from "../model";
import type { CollectionDetailDto, CollectionDto } from "./dto";
import { toCollection, toCollectionDetail } from "./mapper";

export interface CollectionInput {
  title: string;
  description: string;
  visibility: Visibility;
  pinColor: PinColor;
  /** 지도 핀 아이콘 이름. 빈 문자열이면 지움 (수정에서만) */
  pinIcon?: string | null;
  /** 탐색 화면 노출 여부 (수정에서만) */
  isListed?: boolean;
  /** 유료 가격(원). null이면 무료. 크리에이터의 전체 공개 컬렉션만 */
  price?: number | null;
}

export type CollectionUpdateInput = Partial<CollectionInput> & {
  removePlaceIds?: string[];
  saleStatus?: Exclude<CollectionSaleStatus, "FREE">;
};

/** 결제 수단: 지금은 테스트 결제만. PG 연결 후 결제창 승인 정보가 추가됩니다. */
export type PaymentMethod = "TEST";

export const collectionApi = {
  mine: async () => (await http.get<CollectionDto[]>("/collections")).map(toCollection),
  byUser: async (username: string) => (await http.get<CollectionDto[]>(`/users/${username}/collections`)).map(toCollection),
  /** 컬렉션 제목 검색 (최대 50개, 탐색 비노출 제외, common 5.20). 항목은 프로필 컬렉션 탭과 같은 모양입니다. */
  search: async (q: string, signal?: AbortSignal) =>
    (await http.get<{ items: CollectionDto[] }>("/search", { query: { q, type: "collection" }, signal })).items.map(toCollection),
  get: async (id: string) => toCollectionDetail(await http.get<CollectionDetailDto>(`/collections/${id}`)),
  create: async (input: CollectionInput) => toCollection(await http.post<CollectionDto>("/collections", input)),
  /** 여러 항목을 함께 바꾸므로 PUT. 보내지 않은 항목은 그대로 둡니다. removePlaceIds(장소 id)는 컬렉션에서만 빼고 저장한 장소는 남깁니다. */
  update: async (id: string, input: CollectionUpdateInput) =>
    toCollection(await http.put<CollectionDto>(`/collections/${id}`, input)),
  remove: (id: string) => http.delete<void>(`/collections/${id}`),
  /** 내 저장 장소(장소 id)를 보낸 순서대로 맨 뒤에 담습니다. 이미 담긴 장소는 건너뛰고, 저장하지 않은 장소가 섞이면 아무것도 담지 않습니다(400 PLACE_NOT_SAVED). */
  addPlaces: async (id: string, placeIds: string[]) =>
    toCollection(await http.post<CollectionDto>(`/collections/${id}/items`, { placeIds })),
  /**
   * 내 컬렉션 순서 (#584). 보낸 컬렉션을 보낸 순서대로 앞에 두고, 보내지 않은 컬렉션은 기존 순서대로 뒤에 둡니다.
   * 새 순서의 내 컬렉션 목록(GET /collections와 같음)을 돌려줍니다. 빈 목록은 400 NO_COLLECTION_SELECTED.
   */
  reorder: async (collectionIds: string[]) =>
    (await http.put<CollectionDto[]>("/collections/reorder", { collectionIds })).map(toCollection),
  /** 장소(장소 id)를 보낸 순서대로 앞에 두고, 보내지 않은 장소는 기존 순서대로 뒤에 둡니다. */
  reorderPlaces: async (id: string, placeIds: string[]) =>
    toCollection(await http.put<CollectionDto>(`/collections/${id}/items/reorder`, { placeIds })),
  /** 유료 컬렉션 단건 구매. amount는 화면에 보여 준 가격 (서버 가격과 다르면 거절) */
  purchase: async (id: string, input: { method: PaymentMethod; amount: number }) =>
    toCollectionDetail(await http.post<CollectionDetailDto>(`/collections/${id}/purchase`, input)),
  /** 구매를 유지한 사람의 별점. 1~5 정수이고, 다시 보내면 바뀝니다. */
  rate: (id: string, score: number) => http.put<void>(`/collections/${id}/rating`, { score }),
};
