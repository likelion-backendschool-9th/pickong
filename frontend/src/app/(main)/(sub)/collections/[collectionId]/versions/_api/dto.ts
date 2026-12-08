/* 판매 버전 응답 (common 5.22, #290 · #291). 이 폴더 밖으로 내보내지 않습니다. */

export interface CollectionVersionDto {
  versionNo: number;
  title: string;
  description?: string | null;
  placeCount: number;
  createdAt: string;
}

export interface CollectionVersionPlaceDto {
  position: number;
  placeId: string;
  name: string;
  address?: string | null;
  lat: number;
  lng: number;
  category: string;
  phone?: string | null;
  description?: string | null;
  imageUrl?: string | null;
  businessHours?: Array<{ dayOfWeek: number; openTime: number; closeTime: number; closed: boolean }> | null;
}

export interface CollectionVersionDetailDto extends CollectionVersionDto {
  pinColor: string;
  pinIcon?: string | null;
  places: CollectionVersionPlaceDto[];
}
