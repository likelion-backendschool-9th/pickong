import type { VisitStatus } from "./model";

/** 저장 핀 팔레트 색 (place_category_mapping.md 10.5). 서버에는 이 키로 저장합니다. */
export type SavedPinColor = "LIME" | "WHITE" | "AMBER" | "FOREST" | "ROSE" | "VIOLET" | "NAVY" | "INK";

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
  AMBER: { label: "황색", colorToken: "--color-saved-pin-amber", textColorToken: DARK_TEXT },
  FOREST: { label: "진초록", colorToken: "--color-saved-pin-forest", textColorToken: LIGHT_TEXT },
  ROSE: { label: "장미", colorToken: "--color-saved-pin-rose", textColorToken: LIGHT_TEXT },
  VIOLET: { label: "보라", colorToken: "--color-saved-pin-violet", textColorToken: LIGHT_TEXT },
  NAVY: { label: "남색", colorToken: "--color-saved-pin-navy", textColorToken: LIGHT_TEXT },
  INK: { label: "먹색", colorToken: "--color-saved-pin-ink", textColorToken: LIGHT_TEXT },
};

export const SAVED_PIN_COLORS = Object.keys(SAVED_PIN_PALETTE) as SavedPinColor[];

/** 지금까지의 저장 핀 모습: 가고 싶은 곳은 연두, 방문 완료는 흰색 */
export const DEFAULT_SAVED_PIN_COLORS: SavedPinColors = { WANT_TO_GO: "LIME", VISITED: "WHITE" };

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
