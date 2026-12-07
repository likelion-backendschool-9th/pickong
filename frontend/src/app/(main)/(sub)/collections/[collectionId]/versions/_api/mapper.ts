import type { CollectionVersionDetailDto, CollectionVersionDto } from "./dto";

/** 판매 버전 목록의 한 줄. 구매가 승인될 때 내용이 바뀌었으면 하나씩 생깁니다. */
export interface CollectionVersion {
  versionNo: number;
  title: string;
  description: string | null;
  placeCount: number;
  createdAt: string;
}

/** 요일(0=일 ~ 6=토)의 영업시간. 시각은 자정부터의 분, 1440을 넘는 종료는 다음 날입니다. */
export interface VersionBusinessHours {
  dayOfWeek: number;
  openTime: number;
  closeTime: number;
  closed: boolean;
}

/** 구매 당시 장소. 원본 장소가 바뀌거나 지워져도 그대로입니다. */
export interface CollectionVersionPlace {
  position: number;
  placeId: string;
  name: string;
  address: string | null;
  lat: number;
  lng: number;
  category: string;
  phone: string | null;
  description: string | null;
  /** 구매 당시 장소 사진 (#352) */
  imageUrl: string | null;
  businessHours: VersionBusinessHours[];
}

export interface CollectionVersionDetail extends CollectionVersion {
  pinColor: string;
  pinIcon: string | null;
  places: CollectionVersionPlace[];
}

export function toVersion(raw: CollectionVersionDto): CollectionVersion {
  return {
    versionNo: raw.versionNo,
    title: raw.title,
    description: raw.description || null,
    placeCount: raw.placeCount,
    createdAt: raw.createdAt,
  };
}

export function toVersionDetail(raw: CollectionVersionDetailDto): CollectionVersionDetail {
  return {
    ...toVersion(raw),
    pinColor: raw.pinColor,
    pinIcon: raw.pinIcon || null,
    places: raw.places
      .map((p) => ({
        position: p.position,
        placeId: p.placeId,
        name: p.name,
        address: p.address ?? null,
        lat: p.lat,
        lng: p.lng,
        category: p.category,
        phone: p.phone || null,
        description: p.description || null,
        imageUrl: p.imageUrl || null,
        businessHours: [...(p.businessHours ?? [])].sort((a, b) => a.dayOfWeek - b.dayOfWeek),
      }))
      .sort((a, b) => a.position - b.position),
  };
}
