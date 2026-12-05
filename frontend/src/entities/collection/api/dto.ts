import type { Visibility } from "@/shared/config/visibility";
import type { PlaceDto } from "@/entities/place";
import type { UserSummaryDto } from "@/entities/user";
import type { CollectionSaleStatus, PinColor } from "../model";

export interface CollectionDto {
  id: string;
  owner: UserSummaryDto;
  title: string;
  description: string | null;
  coverImageUrl: string | null;
  visibility: Visibility;
  pinColor: PinColor;
  /** 지도 핀 아이콘 이름. 없으면 null */
  pinIcon: string | null;
  /** 탐색 화면 노출 여부 */
  isListed: boolean;
  placeCount: number;
  isMine: boolean;
  price: number | null;
  isPurchased: boolean;
  saleStatus?: CollectionSaleStatus;
  isLocked: boolean;
}

export interface CollectionDetailDto extends CollectionDto {
  places: (PlaceDto & { savedByMe: boolean })[];
  lockedPlaceCount: number;
  canPurchase?: boolean;
}
