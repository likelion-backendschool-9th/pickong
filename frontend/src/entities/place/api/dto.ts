import type { Visibility } from "@/shared/config/visibility";
import type { HoursException, PlaceCategory, SavedPlaceSourceType, VisitStatus, WeeklyHours } from "../model";

export interface PlaceDto {
  id: string;
  name: string;
  address: string | null;
  region: string | null;
  lat: number;
  lng: number;
  category: PlaceCategory;
  isCustom: boolean;
  visibility: Visibility;
  description: string | null;
  imageUrl: string | null;
  businessHours: { open: string; close: string; closedDays: number[] } | null;
}

export interface PlaceClusterDto {
  lat: number;
  lng: number;
  count: number;
  bounds: { west: number; south: number; east: number; north: number };
}

export interface PlacesInBoundsDto {
  places: (PlaceDto | PublicMapPlaceDto)[];
  clusters: PlaceClusterDto[];
}

export interface PublicMapPlaceDto extends Pick<PlaceDto, "id" | "name" | "address" | "lat" | "lng"> {
  category: string | null;
  sourceType: string;
}

export interface SavedPlaceDto {
  id: string;
  place: PlaceDto;
  collectionIds: string[];
  visitStatus: VisitStatus;
  memo: string | null;
  savedAt: string;
  source: { type: SavedPlaceSourceType; refId: string | null; label: string };
}

export interface PlaceDetailDto {
  place: Omit<PlaceDto, "category" | "region" | "description" | "businessHours"> &
    Partial<Pick<PlaceDto, "region" | "description" | "businessHours">> & { category: string | null };
  weeklyHours: WeeklyHours[];
  hoursExceptions: HoursException[];
  hasPersonalRecords?: boolean;
  saved: SavedPlaceDto | null;
  discoveredFrom?: { postId: string; authorUsername: string; quote: string; imageUrl: string | null } | null;
  relatedPostCount?: number;
  visits?: { planId: string; title: string; date: string }[];
  isOwner?: boolean;
}

/**
 * GET/PUT /me/pin-colors.
 * saved: 방문 상태 → 저장 핀 팔레트 키, system: 카테고리 → 카테고리 핀 팔레트 키.
 * PUT은 보낸 쪽(saved · system)만 바꾸고, 응답은 늘 둘 다 돌려줍니다.
 */
export interface PinColorsDto {
  saved: Partial<Record<VisitStatus, string>>;
  system?: Partial<Record<string, string>>;
}

export type PinColorsUpdateDto = Partial<{
  saved: Record<VisitStatus, string>;
  system: Record<PlaceCategory, string>;
}>;
