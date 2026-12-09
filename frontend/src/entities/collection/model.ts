import type { Visibility } from "@/shared/config/visibility";
import type { Place } from "@/entities/place";
import type { UserSummary } from "@/entities/user";

export type PinColor = "LIME" | "GREEN" | "BROWN";

export type CollectionSaleStatus = "FREE" | "PAUSED" | "ON_SALE";

export interface Collection {
  id: string;
  owner: UserSummary;
  title: string;
  description: string;
  coverImageUrl: string | null;
  visibility: Visibility;
  pinColor: PinColor;
  /** 지도 핀 아이콘 이름. 없으면 null */
  pinIcon: string | null;
  /** 탐색 화면 노출 여부 */
  isListed: boolean;
  placeCount: number;
  isMine: boolean;
  /** 유료 컬렉션 가격(원). null이면 무료 */
  price: number | null;
  /** 내가 구매한 유료 컬렉션. 상세에서는 purchaseId가 있을 때만 true로 봅니다. */
  isPurchased: boolean;
  saleStatus?: CollectionSaleStatus;
  /** 유료인데 내 것도 아니고 사지 않아서 미리보기만 볼 수 있음 */
  isLocked: boolean;
  /** 별점 평균. 유료이고 점수가 있을 때만 소수 한 자리. 없으면 null */
  ratingAverage: number | null;
  /** 별점을 남긴 사람 수 */
  ratingCount: number;
  /** 환불되지 않은 구매 수 */
  salesCount: number;
}

export interface CollectionDetail extends Collection {
  /** 잠긴 컬렉션이면 미리보기 장소만 들어 있습니다. */
  places: (Place & { savedByMe: boolean })[];
  /** 잠겨서 보이지 않는 장소 수 */
  lockedPlaceCount: number;
  /** 내 ACTIVE 구매 ID. 없으면 null */
  purchaseId: string | null;
  canPurchase: boolean;
  /** 내가 남긴 별점. 구매를 유지할 때만 1~5, 아니면 null */
  myRating: number | null;
}

export const PIN_COLORS: { value: PinColor; label: string }[] = [
  { value: "LIME", label: "라임" },
  { value: "GREEN", label: "그린" },
  { value: "BROWN", label: "브라운" },
];
