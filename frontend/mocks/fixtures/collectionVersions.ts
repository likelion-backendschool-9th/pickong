import type { CollectionVersionPlaceRow, CollectionVersionRow } from "./types.ts";

const ago = (days: number) => new Date(Date.now() - days * 86_400_000).toISOString();

const forest: CollectionVersionPlaceRow = {
  placeId: "p-forest",
  name: "서울숲",
  address: "서울 성동구 뚝섬로 · 예시 주소",
  lat: 37.5444,
  lng: 127.0374,
  category: "PARK",
  phone: null,
  description: "넓은 잔디밭과 사슴 우리",
  imageUrl: "/images/photos/park.jpg",
  businessHours: [],
};

const onyu: CollectionVersionPlaceRow = {
  placeId: "p-onyu",
  name: "카페 온유",
  address: "서울 성동구 성수동2가 · 예시 주소",
  lat: 37.5432,
  lng: 127.0565,
  category: "CAFE",
  phone: "02-000-0000",
  description: null,
  imageUrl: "/images/photos/cafe.jpg",
  businessHours: [
    { dayOfWeek: 0, openTime: 0, closeTime: 0, closed: true },
    { dayOfWeek: 1, openTime: 600, closeTime: 1320, closed: false },
    { dayOfWeek: 5, openTime: 660, closeTime: 1500, closed: false },
  ],
};

const momo: CollectionVersionPlaceRow = {
  placeId: "p-momo",
  name: "소품샵 모모",
  address: "서울 성동구 성수동1가 · 예시 주소",
  lat: 37.547,
  lng: 127.0485,
  category: "SHOP",
  phone: null,
  description: null,
  // 사진은 판매 뒤에 올라와 구매 당시 버전에는 없음
  imageUrl: null,
  businessHours: [],
};

const hanok: CollectionVersionPlaceRow = {
  placeId: "p-hanok",
  name: "북촌 골목",
  address: "서울 종로구 계동 · 예시 주소",
  lat: 37.5826,
  lng: 126.9836,
  category: "STREET",
  phone: null,
  description: null,
  imageUrl: "/images/photos/street.jpg",
  businessHours: [],
};

/**
 * 화면 확인용 판매 버전 (서연의 "서울 사진 명소"). mock은 결제 승인이 없어(confirm 409) 버전이 새로 생기지 않으므로
 * 예전에 팔린 기록으로 넣어 둡니다. 지금 컬렉션이 무료여도 소유자는 예전 버전을 봅니다(백엔드와 같음).
 */
export const collectionVersions: CollectionVersionRow[] = [
  {
    collectionId: "c-photo",
    versionNo: 1,
    title: "서울 사진 명소",
    description: "사진 찍기 좋은 공원과 카페.",
    pinColor: "GREEN",
    pinIcon: null,
    createdAt: ago(25),
    places: [forest, onyu, momo],
  },
  {
    collectionId: "c-photo",
    versionNo: 2,
    title: "서울 사진 명소",
    description: "사진 찍기 좋은 골목과 공원.",
    pinColor: "GREEN",
    pinIcon: null,
    createdAt: ago(5),
    places: [onyu, forest, momo, hanok],
  },
];
