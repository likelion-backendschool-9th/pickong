/**
 * 가입 관심사 고르기(#595). 목록 · 개수 규칙은 서버(GET /interests)가 정하고, 여기서는 고르기 규칙과 화면 문구만 둠
 * 검증은 서버도 다시 하므로 여기 규칙은 버튼을 막고 안내하는 용도임
 */

export interface InterestItem {
  code: string;
  label: string;
  /** 화면용 이모지. 서버 목록에 새 코드가 생겨 아직 없으면 빈 문자열 */
  emoji: string;
}

export interface InterestGroup {
  /** PLACE · MOOD · COMPANION · COURSE_STYLE (모르는 묶음도 서버가 주면 그대로 보여 줌) */
  group: string;
  title: string;
  min: number;
  max: number;
  items: InterestItem[];
}

/** 묶음 제목. 서버에 새 묶음이 생기면 묶음 코드를 그대로 보여 줌 */
const GROUP_TITLE: Record<string, string> = {
  PLACE: "어떤 곳을 좋아하나요?",
  MOOD: "어떤 분위기를 좋아하나요?",
  COMPANION: "누구와 가나요?",
  COURSE_STYLE: "어떻게 다니나요?",
};

const EMOJI: Record<string, string> = {
  CAFE_TOUR: "☕",
  DESSERT_BAKERY: "🥐",
  RESTAURANT_TOUR: "🍜",
  DRINKS: "🍶",
  PHOTO_SPOT: "📸",
  SHOP: "🛍️",
  EXHIBITION_POPUP: "🎨",
  STREET_WALK: "🚶",
  PARK_NATURE: "🌳",
  ATTRACTION: "🗺️",
  QUIET_COZY: "🤫",
  EMOTIONAL: "🕯️",
  TRENDY: "🔥",
  OLD_SCHOOL: "🏮",
  HIDDEN_LOCAL: "🔍",
  SCENIC_VIEW: "🌅",
  NIGHT_VIEW: "🌃",
  RETRO: "📼",
  SOLO: "🙋",
  WITH_FRIENDS: "👯",
  WITH_PARTNER: "💑",
  WITH_FAMILY: "👨‍👩‍👧",
  WITH_PET: "🐶",
  WALKING_COURSE: "👟",
  HALF_DAY: "☀️",
  FULL_DAY: "🚗",
  RAINY_DAY_INDOOR: "☔",
};

export const groupTitle = (group: string) => GROUP_TITLE[group] ?? group;
export const interestEmoji = (code: string) => EMOJI[code] ?? "";

/** 이 묶음에서 고른 개수 */
export function selectedCount(group: InterestGroup, selected: readonly string[]): number {
  return group.items.filter((item) => selected.includes(item.code)).length;
}

/**
 * 태그 누르기: 골랐으면 빼고, 안 골랐으면 넣음
 * 묶음 최대 개수가 찼으면 넣지 않고 그대로 돌려줌 → 화면은 같은 배열인지로 "최대" 안내를 띄움
 */
export function toggleInterest(groups: readonly InterestGroup[], selected: readonly string[], code: string): readonly string[] {
  if (selected.includes(code)) return selected.filter((c) => c !== code);
  const group = groups.find((g) => g.items.some((item) => item.code === code));
  if (!group || selectedCount(group, selected) >= group.max) return selected;
  return [...selected, code];
}

/** 모든 묶음이 최소 · 최대 개수 안에 있으면 true (장소 취향을 하나도 안 골랐으면 false) */
export function isInterestSelectionComplete(groups: readonly InterestGroup[], selected: readonly string[]): boolean {
  return groups.length > 0 && groups.every((g) => {
    const count = selectedCount(g, selected);
    return count >= g.min && count <= g.max;
  });
}

/** 개수 안내 문구. 필수 묶음은 "1~3개", 선택 묶음은 "3개까지" */
export function countHint(group: InterestGroup): string {
  return group.min > 0 ? `${group.min}~${group.max}개 골라 주세요` : `${group.max}개까지 고를 수 있어요`;
}
