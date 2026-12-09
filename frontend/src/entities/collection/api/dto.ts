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
  /** 내 ACTIVE 구매 ID. 목록 응답에는 없습니다. */
  purchaseId?: number | string | null;
  saleStatus?: CollectionSaleStatus;
  isLocked: boolean;
  /** 별점 평균. 없으면 null */
  ratingAverage?: number | null;
  ratingCount?: number;
  /** 환불되지 않은 구매 수 */
  salesCount?: number;
}

export interface CollectionDetailDto extends CollectionDto {
  places: (PlaceDto & { savedByMe: boolean })[];
  lockedPlaceCount: number;
  canPurchase?: boolean;
  /** 내 별점. 상세에만 있고, 구매를 유지할 때만 1~5 */
  myRating?: number | null;
}
