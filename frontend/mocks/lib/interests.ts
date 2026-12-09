import { HttpError } from "../router.ts";

/** 관심사 목록(#595). 백엔드 Interest · InterestGroup enum과 같은 순서 · 개수 규칙 */
export const INTEREST_CATALOG = [
  {
    group: "PLACE",
    min: 1,
    max: 3,
    items: [
      { code: "CAFE_TOUR", label: "카페 투어", category: "CAFE" },
      { code: "DESSERT_BAKERY", label: "디저트 · 베이커리", category: "CAFE" },
      { code: "RESTAURANT_TOUR", label: "맛집 탐방", category: "RESTAURANT" },
      { code: "DRINKS", label: "술 한잔", category: "RESTAURANT" },
      { code: "PHOTO_SPOT", label: "인생샷 명소", category: "PHOTO_SPOT" },
      { code: "SHOP", label: "소품샵 · 편집숍", category: "SHOP" },
      { code: "EXHIBITION_POPUP", label: "전시 · 팝업", category: "EXHIBITION" },
      { code: "STREET_WALK", label: "골목 산책", category: "STREET" },
      { code: "PARK_NATURE", label: "공원 · 자연", category: "PARK" },
      { code: "ATTRACTION", label: "여행 명소", category: "ATTRACTION" },
    ],
  },
  {
    group: "MOOD",
    min: 0,
    max: 3,
    items: [
      { code: "QUIET_COZY", label: "조용하고 아늑한", category: null },
      { code: "EMOTIONAL", label: "감성 가득한", category: null },
      { code: "TRENDY", label: "힙하고 트렌디한", category: null },
      { code: "OLD_SCHOOL", label: "오래된 노포", category: null },
      { code: "HIDDEN_LOCAL", label: "숨은 로컬 명소", category: null },
      { code: "SCENIC_VIEW", label: "뷰 맛집", category: null },
      { code: "NIGHT_VIEW", label: "야경 명소", category: null },
      { code: "RETRO", label: "레트로", category: null },
    ],
  },
  {
    group: "COMPANION",
    min: 0,
    max: 3,
    items: [
      { code: "SOLO", label: "혼자서", category: null },
      { code: "WITH_FRIENDS", label: "친구와", category: null },
      { code: "WITH_PARTNER", label: "연인과", category: null },
      { code: "WITH_FAMILY", label: "가족과", category: null },
      { code: "WITH_PET", label: "반려동물과", category: null },
    ],
  },
  {
    group: "COURSE_STYLE",
    min: 0,
    max: 3,
    items: [
      { code: "WALKING_COURSE", label: "걸어서 도는 동네 코스", category: null },
      { code: "HALF_DAY", label: "여유로운 반나절", category: null },
      { code: "FULL_DAY", label: "하루 꽉 찬 여행", category: null },
      { code: "RAINY_DAY_INDOOR", label: "비 오는 날 실내 코스", category: null },
    ],
  },
] as const;

const ORDER: string[] = INTEREST_CATALOG.flatMap((g) => g.items.map((i) => i.code));
const GROUP_OF = new Map<string, string>(INTEREST_CATALOG.flatMap((g) => g.items.map((i) => [i.code, g.group] as const)));

/**
 * 백엔드 InterestSelection과 같은 검증. 통과하면 목록 순서로 정렬한 코드를 돌려줌
 * 모르는 코드 · 문자열 아님 · 중복 → 400 INVALID_INTEREST, 묶음별 개수 밖(빠짐 · null 포함) → 400 INTEREST_COUNT_OUT_OF_RANGE
 */
export function validateInterests(value: unknown): string[] {
  const codes: unknown[] = Array.isArray(value) ? value : [];
  const seen = new Set<string>();
  for (const code of codes) {
    if (typeof code !== "string" || !GROUP_OF.has(code) || seen.has(code)) {
      throw new HttpError(400, "INVALID_INTEREST", "관심사를 다시 골라 주세요.");
    }
    seen.add(code);
  }
  for (const group of INTEREST_CATALOG) {
    const count = [...seen].filter((code) => GROUP_OF.get(code) === group.group).length;
    if (count < group.min || count > group.max) {
      throw new HttpError(400, "INTEREST_COUNT_OUT_OF_RANGE", "관심사 개수를 확인해 주세요. 좋아하는 곳은 1~3개, 나머지는 3개까지 고를 수 있어요.");
    }
  }
  return ORDER.filter((code) => seen.has(code));
}

/** 내 관심사(#595). 기존 회원처럼 고른 적 없는 빈 목록으로 시작함. 추천 탭(#602)이 읽음 */
export const myInterests: { codes: string[] } = { codes: [] };

/** 고른 관심사 중 장소 취향(PLACE)과 짝이 되는 장소 카테고리 (중복 없음). 백엔드 getPlaceCategories와 같음 */
export function placeCategoriesOf(codes: readonly string[]): string[] {
  const place = INTEREST_CATALOG.find((g) => g.group === "PLACE");
  const categories = (place?.items ?? []).filter((item) => codes.includes(item.code)).map((item) => item.category);
  return [...new Set(categories)];
}
