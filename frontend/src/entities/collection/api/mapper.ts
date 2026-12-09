import { toPlace } from "@/entities/place";
import { toUserSummary } from "@/entities/user";
import type { Collection, CollectionDetail } from "../model";
import type { CollectionDetailDto, CollectionDto } from "./dto";

export const toCollection = (dto: CollectionDto): Collection => ({
  id: dto.id,
  owner: toUserSummary(dto.owner),
  title: dto.title,
  description: dto.description ?? "",
  coverImageUrl: dto.coverImageUrl ?? null,
  visibility: dto.visibility,
  pinColor: dto.pinColor,
  pinIcon: dto.pinIcon ?? null,
  isListed: dto.isListed ?? true,
  placeCount: dto.placeCount,
  isMine: dto.isMine,
  price: dto.price ?? null,
  isPurchased: false,
  saleStatus: dto.saleStatus,
  isLocked: dto.isLocked ?? false,
  ratingAverage: dto.ratingAverage ?? null,
  ratingCount: dto.ratingCount ?? 0,
  salesCount: dto.salesCount ?? 0,
});

export const toCollectionDetail = (dto: CollectionDetailDto): CollectionDetail => {
  const purchaseId = dto.purchaseId == null || dto.purchaseId === "" ? null : String(dto.purchaseId);
  const isPurchased = dto.isPurchased === true && purchaseId != null;
  return {
    ...toCollection(dto),
    isPurchased,
    purchaseId,
    places: dto.places.map((p) => ({ ...toPlace(p), savedByMe: p.savedByMe })),
    lockedPlaceCount: dto.lockedPlaceCount ?? 0,
    canPurchase: dto.canPurchase === true,
    myRating: dto.myRating ?? null,
  };
};
