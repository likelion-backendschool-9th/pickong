import type { MarkerAppearance } from "@/shared/map";
import type { LucideIcon } from "lucide-react";
import { ALL_CATEGORIES, CATEGORY_PIN_ICON } from "./categories";
import type { PlaceCategory, VisitStatus } from "./model";

/** 저장 핀 팔레트 색 (place_category_mapping.md 10.5). 서버에는 이 키로 저장합니다. */
export type SavedPinColor = "LIME" | "WHITE" | "GRAY" | "AMBER" | "FOREST" | "ROSE" | "VIOLET" | "NAVY" | "INK";

/** 방문 상태별 저장 핀 색 */
export type SavedPinColors = Record<VisitStatus, SavedPinColor>;

/** 저장 핀 한 색의 모습: 핀 배경 색 토큰과 번호 글자 색 토큰 (globals.css의 CSS 변수 이름) */
export interface SavedPinSwatch {
  label: string;
  colorToken: string;
  textColorToken: string;
}

const DARK_TEXT = "--color-saved-pin-text-dark";
const LIGHT_TEXT = "--color-saved-pin-text-light";

/** 고를 수 있는 색과 화면에 보이는 순서 */
export const SAVED_PIN_PALETTE: Record<SavedPinColor, SavedPinSwatch> = {
  LIME: { label: "연두", colorToken: "--color-saved-pin-lime", textColorToken: DARK_TEXT },
  WHITE: { label: "흰색", colorToken: "--color-saved-pin-white", textColorToken: DARK_TEXT },
  GRAY: { label: "회색", colorToken: "--color-saved-pin-gray", textColorToken: DARK_TEXT },
  AMBER: { label: "황색", colorToken: "--color-saved-pin-amber", textColorToken: DARK_TEXT },
  FOREST: { label: "진초록", colorToken: "--color-saved-pin-forest", textColorToken: LIGHT_TEXT },
  ROSE: { label: "장미", colorToken: "--color-saved-pin-rose", textColorToken: LIGHT_TEXT },
  VIOLET: { label: "보라", colorToken: "--color-saved-pin-violet", textColorToken: LIGHT_TEXT },
  NAVY: { label: "남색", colorToken: "--color-saved-pin-navy", textColorToken: LIGHT_TEXT },
  INK: { label: "먹색", colorToken: "--color-saved-pin-ink", textColorToken: LIGHT_TEXT },
};

export const SAVED_PIN_COLORS = Object.keys(SAVED_PIN_PALETTE) as SavedPinColor[];

/** 저장 핀 기본 색: 가고 싶은 곳은 연두, 방문 완료는 회색(다녀온 곳을 흐리게, #490) */
export const DEFAULT_SAVED_PIN_COLORS: SavedPinColors = { WANT_TO_GO: "LIME", VISITED: "GRAY" };

/** 설정 화면에서 방문 상태를 부르는 이름 */
export const VISIT_STATUS_PIN_LABEL: Record<VisitStatus, string> = {
  WANT_TO_GO: "가고 싶은 곳",
  VISITED: "방문 완료",
};

export const isSavedPinColor = (value: unknown): value is SavedPinColor =>
  typeof value === "string" && Object.hasOwn(SAVED_PIN_PALETTE, value);

/** 팔레트에 없는 값(서버에 새 색이 먼저 생긴 경우 등)은 그 상태의 기본 색으로 바꿉니다. */
export function normalizeSavedPinColors(value: Partial<Record<VisitStatus, unknown>> | null | undefined): SavedPinColors {
  const pick = (status: VisitStatus) => {
    const color = value?.[status];
    return isSavedPinColor(color) ? color : DEFAULT_SAVED_PIN_COLORS[status];
  };
  return { WANT_TO_GO: pick("WANT_TO_GO"), VISITED: pick("VISITED") };
}

/** 이 방문 상태의 저장 핀 모습 */
export const savedPinSwatch = (colors: SavedPinColors, status: VisitStatus): SavedPinSwatch =>
  SAVED_PIN_PALETTE[colors[status]] ?? SAVED_PIN_PALETTE[DEFAULT_SAVED_PIN_COLORS[status]];

export const sameSavedPinColors = (a: SavedPinColors, b: SavedPinColors) =>
  a.WANT_TO_GO === b.WANT_TO_GO && a.VISITED === b.VISITED;

/* ── 시스템 핀 (SYSTEM 장소의 카테고리 핀) ─────────────────── */

/** 카테고리 핀 팔레트 색 (place_category_mapping.md 10.2). 서버에는 이 키로 저장합니다. */
export type SystemPinColor =
  | "ORANGE"
  | "BROWN"
  | "PINK"
  | "PURPLE"
  | "MAGENTA"
  | "TEAL"
  | "GREEN"
  | "INDIGO"
  | "SLATE"
  | "GRAY";

/** 카테고리별 시스템 핀 색 */
export type SystemPinColors = Record<PlaceCategory, SystemPinColor>;

/** 카테고리 핀 한 색의 모습. 핀 위에는 늘 흰 아이콘을 그립니다. */
export interface SystemPinSwatch {
  label: string;
  colorToken: string;
}

/** 고를 수 있는 색과 화면에 보이는 순서. 모두 흰 아이콘 · 지도 배경과 대비 3:1 이상입니다. */
export const SYSTEM_PIN_PALETTE: Record<SystemPinColor, SystemPinSwatch> = {
  ORANGE: { label: "주황", colorToken: "--color-pin-orange" },
  BROWN: { label: "갈색", colorToken: "--color-pin-brown" },
  PINK: { label: "분홍", colorToken: "--color-pin-pink" },
  PURPLE: { label: "보라", colorToken: "--color-pin-purple" },
  MAGENTA: { label: "자주", colorToken: "--color-pin-magenta" },
  TEAL: { label: "청록", colorToken: "--color-pin-teal" },
  GREEN: { label: "초록", colorToken: "--color-pin-green" },
  INDIGO: { label: "남색", colorToken: "--color-pin-indigo" },
  SLATE: { label: "회청", colorToken: "--color-pin-slate" },
  GRAY: { label: "회색", colorToken: "--color-pin-gray" },
};

export const SYSTEM_PIN_COLORS = Object.keys(SYSTEM_PIN_PALETTE) as SystemPinColor[];

/** 카테고리별 기본 색 (place_category_mapping.md 10.2의 색상표) */
export const DEFAULT_SYSTEM_PIN_COLORS: SystemPinColors = {
  RESTAURANT: "ORANGE",
  CAFE: "BROWN",
  SHOP: "PINK",
  EXHIBITION: "PURPLE",
  PHOTO_SPOT: "MAGENTA",
  ATTRACTION: "TEAL",
  PARK: "GREEN",
  STATION: "INDIGO",
  STREET: "SLATE",
  ETC: "GRAY",
};

export const isSystemPinColor = (value: unknown): value is SystemPinColor =>
  typeof value === "string" && Object.hasOwn(SYSTEM_PIN_PALETTE, value);

/** 팔레트에 없는 값은 그 카테고리의 기본 색으로 바꿉니다. */
export function normalizeSystemPinColors(value: Partial<Record<string, unknown>> | null | undefined): SystemPinColors {
  return Object.fromEntries(
    ALL_CATEGORIES.map((category) => {
      const color = value?.[category];
      return [category, isSystemPinColor(color) ? color : DEFAULT_SYSTEM_PIN_COLORS[category]];
    }),
  ) as SystemPinColors;
}

export const sameSystemPinColors = (a: SystemPinColors, b: SystemPinColors) =>
  ALL_CATEGORIES.every((category) => a[category] === b[category]);

/** 이 카테고리의 시스템 핀 색. 모르는 카테고리나 카테고리가 없는 장소(null)는 기타 */
export const systemPinSwatch = (colors: SystemPinColors, category: PlaceCategory | string | null): SystemPinSwatch =>
  SYSTEM_PIN_PALETTE[(category && colors[category as PlaceCategory]) || colors.ETC] ?? SYSTEM_PIN_PALETTE[DEFAULT_SYSTEM_PIN_COLORS.ETC];

/** 카테고리 핀 아이콘. 모르는 카테고리나 카테고리가 없는 장소(null)는 기타. SYSTEM 핀과 찜콩 핀이 같이 씁니다 */
export const categoryPinIcon = (category: PlaceCategory | string | null): LucideIcon =>
  (category && Object.hasOwn(CATEGORY_PIN_ICON, category) ? CATEGORY_PIN_ICON[category as PlaceCategory] : null) ?? CATEGORY_PIN_ICON.ETC;

/**
 * 찜콩 핀 안의 아이콘. 기타 · 모르는 카테고리 · 카테고리가 없는 장소는 아이콘 없이 빈 원입니다
 * (기타 아이콘이 핀 모양이라 핀 안에 핀이 겹쳐 보임)
 */
export const savedPinIcon = (category: PlaceCategory | string | null): LucideIcon | undefined => {
  const icon = categoryPinIcon(category);
  return icon === CATEGORY_PIN_ICON.ETC ? undefined : icon;
};

/** 지도 카테고리 핀 모습: 회원이 고른 색(없으면 기본 색)과 카테고리 아이콘. 모르는 카테고리는 기타 */
export function categoryPin(
  category: PlaceCategory | string | null,
  colors: SystemPinColors = DEFAULT_SYSTEM_PIN_COLORS,
): MarkerAppearance {
  return {
    colorToken: systemPinSwatch(colors, category).colorToken,
    icon: categoryPinIcon(category),
  };
}

/* ── 핀 색 설정 전체 (GET/PUT /me/pin-colors) ─────────────────── */

export interface PinColors {
  saved: SavedPinColors;
  system: SystemPinColors;
}

export const DEFAULT_PIN_COLORS: PinColors = { saved: DEFAULT_SAVED_PIN_COLORS, system: DEFAULT_SYSTEM_PIN_COLORS };
