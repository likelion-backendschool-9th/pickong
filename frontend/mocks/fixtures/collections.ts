import { ALLEY_PLACE_ID } from "./places.ts";
import type { CollectionRow, SavedPlaceRow } from "./types.ts";

const ago = (days: number) => new Date(Date.now() - days * 86_400_000).toISOString();

export const collections: CollectionRow[] = [
  {
    id: "c-cafe",
    ownerId: "u-seoyeon",
    title: "성수 카페",
    description: "햇살 좋은 자리, 오래 머물고 싶은 카페.",
    coverImageUrl: "/images/photos/cafe.jpg",
    visibility: "PRIVATE",
    pinColor: "LIME",
    createdAt: ago(40),
  },
  {
    id: "c-photo",
    ownerId: "u-seoyeon",
    title: "서울 사진 명소",
    description: "사진 찍기 좋은 골목과 공원.",
    coverImageUrl: "/images/photos/park.jpg",
    visibility: "PUBLIC",
    pinColor: "GREEN",
    createdAt: ago(30),
  },
  {
    id: "c-weekend",
    ownerId: "u-seoyeon",
    title: "주말에 가볼 곳",
    description: "",
    coverImageUrl: "/images/photos/shop.jpg",
    visibility: "PRIVATE",
    pinColor: "BROWN",
    createdAt: ago(10),
  },
  {
    id: "c-jimin-seongsu",
    ownerId: "u-jimin",
    title: "성수 카페",
    description: "햇살 좋은 자리, 오래 머물고 싶은 공간.",
    coverImageUrl: "/images/photos/cafe.jpg",
    visibility: "PUBLIC",
    pinColor: "LIME",
    createdAt: ago(20),
  },
  {
    id: "c-jimin-photo",
    ownerId: "u-jimin",
    title: "서울 사진 명소",
    description: "",
    coverImageUrl: "/images/photos/park.jpg",
    visibility: "PUBLIC",
    pinColor: "GREEN",
    createdAt: ago(18),
  },
  {
    // 유료 컬렉션 예시: 크리에이터 지민의 큐레이션 (미리보기 2곳 · 구매 후 전체)
    id: "c-jimin-hidden",
    ownerId: "u-jimin",
    title: "성수 숨은 카페 지도",
    description: "3년 동안 다니며 고른 조용한 카페만 모았어요. 자리 · 콘센트 · 디저트 메모 포함.",
    coverImageUrl: "/images/photos/cafe.jpg",
    visibility: "PUBLIC",
    pinColor: "BROWN",
    createdAt: ago(5),
    price: 1900,
  },
];

const saved = (
  id: string,
  ownerId: string,
  placeId: string,
  collectionIds: string[],
  extra: Partial<SavedPlaceRow> = {},
): SavedPlaceRow => ({
  id,
  ownerId,
  placeId,
  collectionIds,
  visitStatus: "WANT_TO_GO",
  memo: "",
  savedAt: ago(Number(id.replace(/\D/g, "")) || 1),
  source: { type: "POST", refId: "post-3", label: "지인 피드에서 발견" },
  ...extra,
});

export const savedPlaces: SavedPlaceRow[] = [
  saved("sp-1", "u-seoyeon", "p-onyu", ["c-cafe"], {
    source: { type: "POST", refId: "post-1", label: "jimin님의 게시물에서 발견" },
  }),
  saved("sp-2", "u-seoyeon", "p-salt", ["c-cafe"], {
    source: { type: "POST", refId: "post-2", label: "minsu님의 게시물에서 발견" },
  }),
  saved("sp-3", "u-seoyeon", "p-gyeol", ["c-weekend"], {
    source: { type: "SEARCH", refId: null, label: "직접 검색해서 저장" },
  }),
  saved("sp-4", "u-seoyeon", "p-yeonmu", ["c-photo", "c-weekend"], {
    visitStatus: "VISITED",
  }),
  saved("sp-5", "u-seoyeon", "p-hanok", ["c-photo"], {
    source: { type: "POST", refId: "post-4", label: "yujin님의 게시물에서 발견" },
  }),
  saved("sp-6", "u-seoyeon", "p-rest-a", [], {
    source: { type: "LINK_IMPORT", refId: null, label: "블로그 링크에서 가져옴" },
  }),
  saved("sp-7", "u-seoyeon", "p-cinema", []),
  saved("sp-8", "u-seoyeon", "p-book", ["c-weekend"], { visitStatus: "VISITED" }),
  saved("sp-9", "u-seoyeon", "p-baram", ["c-cafe"], {
    source: { type: "POST", refId: "post-4", label: "yujin님의 게시물에서 발견" },
  }),

  saved("sp-10", "u-seoyeon", ALLEY_PLACE_ID, ["c-photo"], {
    source: { type: "CUSTOM", refId: null, label: "직접 등록한 장소" },
  }),
  saved("sp-11", "u-seoyeon", "p-my-bench", [], {
    source: { type: "CUSTOM", refId: null, label: "직접 등록한 장소" },
  }),

  saved("sp-101", "u-jimin", "p-onyu", ["c-jimin-seongsu", "c-jimin-hidden"]),
  saved("sp-102", "u-jimin", "p-momo", ["c-jimin-seongsu"]),
  saved("sp-103", "u-jimin", "p-salt", ["c-jimin-seongsu", "c-jimin-hidden"]),
  saved("sp-104", "u-jimin", "p-forest", ["c-jimin-photo"]),
  saved("sp-105", "u-jimin", "p-forest-view", ["c-jimin-photo"]),
  saved("sp-106", "u-jimin", "g-1", ["c-jimin-hidden"]),
  saved("sp-107", "u-jimin", "g-6", ["c-jimin-hidden"]),
  saved("sp-108", "u-jimin", "g-3", ["c-jimin-hidden"]),
  saved("sp-109", "u-jimin", "g-9", ["c-jimin-hidden"]),
];
