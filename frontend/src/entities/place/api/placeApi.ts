import { http } from "@/shared/api/http";
import type { Visibility } from "@/shared/config/visibility";
import type { LatLngBounds } from "@/shared/lib/geo";
import type { MapPlace, PlaceCategory, PlacesInBounds, SavedPlace, SavedPlaceSourceType, SaveResult, VisitStatus } from "../model";
import type { PinColors } from "../pinColors";
import type { PinColorsDto, PinColorsUpdateDto, PlaceDetailDto, PlaceDto, PlacesInBoundsDto, SavedPlaceDto } from "./dto";
import { toPlace, toPlaceDetail, toPinColors, toPlacesInBounds, toSavedPlace } from "./mapper";

export interface CreateCustomPlaceInput {
  name: string;
  lat: number;
  lng: number;
  description: string;
  category: PlaceCategory;
  visibility: Visibility;
  imageUrl: string | null;
}

export interface SavePlacesInput {
  placeIds: string[];
  collectionIds: string[];
  source?: { type: SavedPlaceSourceType; refId: string | null; label: string };
}

export interface UpdateSavedPlacesInput {
  ids: string[];
  visitStatus?: VisitStatus;
  addCollectionIds?: string[];
  removeCollectionIds?: string[];
  setCollectionIds?: string[];
}

/**
 * 지도 범위 조회 조건.
 * system: true면 출처가 SYSTEM인 장소만, false면 SYSTEM이 아닌 장소만. 없으면 전체
 */
export interface PlaceBoundsFilter {
  category: PlaceCategory | null;
  system?: boolean;
}

const boundsQuery = (b: LatLngBounds, { category, system }: PlaceBoundsFilter) => ({
  bbox: [b.west, b.south, b.east, b.north].join(","),
  ...(category && { category }),
  ...(system !== undefined && { system: String(system) }),
});

export const placeApi = {
  search: async (q: string, signal?: AbortSignal) =>
    (await http.get<PlaceDto[]>("/places/search", { query: { q }, signal })).map(toPlace),
  detail: async (id: string, signal?: AbortSignal) =>
    toPlaceDetail(await http.get<PlaceDetailDto>("/places/" + encodeURIComponent(id), { signal })),
  /** 지도 범위 안의 장소 (일반 지도처럼 주변 장소를 깔아 두는 용도). 많으면 서버가 묶어서 돌려줍니다. */
  inBounds: async (b: LatLngBounds, filter: PlaceBoundsFilter, signal?: AbortSignal): Promise<PlacesInBounds> =>
    toPlacesInBounds(await http.get<PlacesInBoundsDto>("/places", { query: boundsQuery(b, filter), signal })),
  /** 지도 범위 안의 장소 목록. 묶지 않습니다 (한 묶음에 든 장소를 보여 주는 용도) */
  listInBounds: async (b: LatLngBounds, filter: PlaceBoundsFilter, signal?: AbortSignal): Promise<MapPlace[]> =>
    toPlacesInBounds(
      await http.get<PlacesInBoundsDto>("/places", { query: { ...boundsQuery(b, filter), cluster: "false" }, signal }),
    ).places,
  createCustom: async (input: CreateCustomPlaceInput) => toPlace(await http.post<PlaceDto>("/places", input)),
};

/** 내 지도 카테고리 칩 설정: 보이는 카테고리를 순서대로 (계정에 저장) */
export const mapCategoryApi = {
  get: async () => (await http.get<{ categories: PlaceCategory[] }>("/me/map-categories")).categories,
  save: async (categories: PlaceCategory[]) =>
    (await http.put<{ categories: PlaceCategory[] }>("/me/map-categories", { categories })).categories,
};

/** 지도 핀 색 설정: 저장 핀은 방문 상태별, 시스템 핀은 카테고리별 팔레트 색 (계정에 저장) */
export const pinColorApi = {
  get: async () => toPinColors(await http.get<PinColorsDto>("/me/pin-colors")),
  /** 보낸 쪽(saved · system)만 바꿉니다. */
  save: async (input: Partial<PinColors>) =>
    toPinColors(await http.put<PinColorsDto>("/me/pin-colors", input satisfies PinColorsUpdateDto)),
};

export const savedPlaceApi = {
  list: async (): Promise<SavedPlace[]> => (await http.get<SavedPlaceDto[]>("/saved-places")).map(toSavedPlace),
  save: (input: SavePlacesInput) => http.post<SaveResult>("/saved-places", input),
  update: async (input: UpdateSavedPlacesInput) =>
    (await http.patch<SavedPlaceDto[]>("/saved-places", input)).map(toSavedPlace),
  remove: (ids: string[]) => http.delete<void>("/saved-places", { ids }),
};
