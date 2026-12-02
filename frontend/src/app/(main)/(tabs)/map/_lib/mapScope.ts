/**
 * 지도 표시 범위 (#300): 내 지도에 어떤 핀을 그릴지. 내 장소는 찜콩(저장)한 장소 전체이고,
 * 게시물 장소는 내가 볼 수 있는 게시물에 올라간 장소입니다. 계정에 저장합니다(GET · PATCH /me/map-settings).
 */
export type MapScope = "MINE_AND_FEED" | "ALL" | "MINE_ONLY";

/** 저장한 적이 없을 때 (백엔드 기본값과 같음) */
export const DEFAULT_MAP_SCOPE: MapScope = "MINE_AND_FEED";

export const MAP_SCOPE_OPTIONS: { value: MapScope; title: string; description: string }[] = [
  { value: "MINE_AND_FEED", title: "내 장소 + 게시물 장소", description: "찜콩한 장소와 내가 볼 수 있는 게시물에 올라온 장소" },
  { value: "ALL", title: "전체", description: "내 장소 · 게시물 장소에 기본 장소(SYSTEM)까지" },
  { value: "MINE_ONLY", title: "내 장소만", description: "찜콩한 장소만 보여요. 검색도 내 장소에서만 해요" },
];

/** 표시 범위별로 그릴 층 */
export interface MapLayers {
  /** 내가 볼 수 있는 게시물에 올라간 장소 */
  feed: boolean;
  /** 기본 장소(SYSTEM). 줌 규칙(systemPlaceView)은 따로 적용 */
  system: boolean;
}

/** 내 장소 핀은 늘 그리고, 게시물 장소 · SYSTEM 장소는 표시 범위에 따라 */
export function mapLayers(scope: MapScope): MapLayers {
  return { feed: scope !== "MINE_ONLY", system: scope === "ALL" };
}

/** 내 장소만 볼 때는 검색도 내 장소 안에서만 (예전 '저장한 곳만 보기'와 같음) */
export const searchesMineOnly = (scope: MapScope) => scope === "MINE_ONLY";

/** 서버 값이 모르는 값이면 기본값으로 (예전 버전 · 잘못된 응답에도 화면이 깨지지 않게) */
export function toMapScope(value: unknown): MapScope {
  return value === "MINE_AND_FEED" || value === "ALL" || value === "MINE_ONLY" ? value : DEFAULT_MAP_SCOPE;
}
