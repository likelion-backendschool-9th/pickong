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

/**
 * 내 장소 핀은 늘 그리고, 게시물 장소 · SYSTEM 장소는 표시 범위에 따라.
 * 저장한 표시 범위를 받기 전(settingsReady false)에는 두 층 모두 조회하지 않습니다.
 * 기본값으로 먼저 조회하면 ‘내 장소만’을 저장한 회원에게도 게시물 장소 요청이 나가기 때문입니다.
 */
export function mapLayers(scope: MapScope, settingsReady = true): MapLayers {
  if (!settingsReady) return { feed: false, system: false };
  return { feed: scope !== "MINE_ONLY", system: scope === "ALL" };
}

/**
 * 저장한 표시 범위가 정해졌는지: 서버 값을 받았거나, 못 받아서 기본값으로 그리기로 한 경우(실패 안내를 띄움).
 * 불러오는 중(placeholder)에는 false입니다.
 */
export const mapSettingsReady = (query: { isPlaceholderData: boolean; isError: boolean }) =>
  !query.isPlaceholderData || query.isError;

/**
 * 지도에 그릴 때 쓰는 표시 범위. 컬렉션을 고르면 저장한 표시 범위와 관계없이 그 컬렉션 장소만 그리므로
 * 게시물 장소 · SYSTEM 장소 층을 끕니다(‘내 장소만’과 같음, #571). 계정에 저장한 값과 검색 범위는 바꾸지 않습니다.
 */
export const mapScopeToDraw = (scope: MapScope, collectionSelected: boolean): MapScope =>
  collectionSelected ? "MINE_ONLY" : scope;

/** 내 장소만 볼 때는 검색도 내 장소 안에서만 (예전 '저장한 곳만 보기'와 같음) */
export const searchesMineOnly = (scope: MapScope) => scope === "MINE_ONLY";

/** 서버 값이 모르는 값이면 기본값으로 (예전 버전 · 잘못된 응답에도 화면이 깨지지 않게) */
export function toMapScope(value: unknown): MapScope {
  return value === "MINE_AND_FEED" || value === "ALL" || value === "MINE_ONLY" ? value : DEFAULT_MAP_SCOPE;
}

/**
 * 지도 위 장소 조회 실패 안내. 실패한 층에 따라 문구를 나눕니다(기본 표시 범위에서는 게시물 장소만 조회함).
 * 실패한 층이 없으면 null
 */
export function layerLoadErrorMessage(failed: { feed: boolean; system: boolean }): string | null {
  if (failed.feed && failed.system) return "게시물 장소와 기본 장소를 불러오지 못했어요.";
  if (failed.feed) return "게시물 장소를 불러오지 못했어요.";
  if (failed.system) return "기본 장소를 불러오지 못했어요.";
  return null;
}

const DEFAULT_SCOPE_TITLE = MAP_SCOPE_OPTIONS.find((o) => o.value === DEFAULT_MAP_SCOPE)?.title ?? "";

/** 저장한 표시 범위를 불러오지 못해 기본값으로 그릴 때의 안내 (‘내 장소만’을 저장한 회원도 기본값으로 보이므로 알립니다) */
export const MAP_SETTINGS_LOAD_ERROR = {
  message: "지도 표시 범위를 불러오지 못했어요",
  detail: `기본값(${DEFAULT_SCOPE_TITLE})으로 보여 드려요. 필터에서 다시 고를 수 있어요.`,
} as const;

/** 표시 범위 저장 실패 안내. 고른 값은 되돌아가므로 그 사실을 함께 알립니다 */
export function mapSettingsSaveErrorToast(reason: string) {
  return { message: "지도 표시 범위를 저장하지 못했어요", detail: `${reason} 이전 설정으로 되돌렸어요.` };
}
