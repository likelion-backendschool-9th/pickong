import { describe, expect, it } from "vitest";
import {
  DEFAULT_MAP_SCOPE,
  layerLoadErrorMessage,
  MAP_SCOPE_OPTIONS,
  MAP_SETTINGS_LOAD_ERROR,
  mapLayers,
  mapScopeToDraw,
  mapSettingsReady,
  mapSettingsSaveErrorToast,
  searchesMineOnly,
  toMapScope,
} from "./mapScope";

describe("layerLoadErrorMessage", () => {
  it("실패한 층에 맞는 문구 (기본 표시 범위에서는 게시물 장소만 조회하므로 '주변 장소'라고 하지 않음)", () => {
    expect(layerLoadErrorMessage({ feed: true, system: false })).toBe("게시물 장소를 불러오지 못했어요.");
    expect(layerLoadErrorMessage({ feed: false, system: true })).toBe("기본 장소를 불러오지 못했어요.");
    expect(layerLoadErrorMessage({ feed: true, system: true })).toBe("게시물 장소와 기본 장소를 불러오지 못했어요.");
  });

  it("실패한 층이 없으면 안내하지 않음", () => {
    expect(layerLoadErrorMessage({ feed: false, system: false })).toBeNull();
  });
});

describe("표시 범위 설정 실패 안내", () => {
  it("불러오기 실패: 기본값 이름을 알려 줌", () => {
    expect(MAP_SETTINGS_LOAD_ERROR.detail).toContain("내 장소 + 게시물 장소");
  });

  it("저장 실패: 이유와 함께 이전 설정으로 되돌렸다고 알림", () => {
    expect(mapSettingsSaveErrorToast("잠시 후 다시 시도해 주세요.")).toEqual({
      message: "지도 표시 범위를 저장하지 못했어요",
      detail: "잠시 후 다시 시도해 주세요. 이전 설정으로 되돌렸어요.",
    });
  });
});

describe("mapLayers", () => {
  it("MINE_AND_FEED(기본): 내 장소 + 게시물 장소, SYSTEM은 그리지 않음", () => {
    expect(mapLayers("MINE_AND_FEED")).toEqual({ feed: true, system: false });
  });

  it("ALL: 게시물 장소와 SYSTEM 장소까지", () => {
    expect(mapLayers("ALL")).toEqual({ feed: true, system: true });
  });

  it("MINE_ONLY: 내 장소만", () => {
    expect(mapLayers("MINE_ONLY")).toEqual({ feed: false, system: false });
  });

  it("저장한 표시 범위를 받기 전에는 어느 범위든 게시물 · SYSTEM 층을 조회하지 않음", () => {
    expect(mapLayers("MINE_AND_FEED", false)).toEqual({ feed: false, system: false });
    expect(mapLayers("ALL", false)).toEqual({ feed: false, system: false });
  });
});

describe("mapSettingsReady", () => {
  it("불러오는 중(placeholder)에는 false", () => {
    expect(mapSettingsReady({ isPlaceholderData: true, isError: false })).toBe(false);
  });

  it("서버 값을 받았으면 true", () => {
    expect(mapSettingsReady({ isPlaceholderData: false, isError: false })).toBe(true);
  });

  it("불러오지 못했으면 기본값으로 그리기로 하고 true (실패 안내는 화면이 띄움)", () => {
    expect(mapSettingsReady({ isPlaceholderData: true, isError: true })).toBe(true);
  });
});

describe("searchesMineOnly", () => {
  it("내 장소만 볼 때만 검색도 내 장소에서", () => {
    expect(searchesMineOnly("MINE_ONLY")).toBe(true);
    expect(searchesMineOnly("MINE_AND_FEED")).toBe(false);
    expect(searchesMineOnly("ALL")).toBe(false);
  });
});

describe("toMapScope", () => {
  it("세 값은 그대로, 모르는 값 · 빈 값은 기본값 MINE_AND_FEED", () => {
    expect(toMapScope("ALL")).toBe("ALL");
    expect(toMapScope("MINE_ONLY")).toBe("MINE_ONLY");
    expect(toMapScope("PUBLIC")).toBe(DEFAULT_MAP_SCOPE);
    expect(toMapScope(undefined)).toBe("MINE_AND_FEED");
  });

  it("선택지는 세 값을 하나씩, 기본값이 맨 앞", () => {
    expect(MAP_SCOPE_OPTIONS.map((o) => o.value)).toEqual(["MINE_AND_FEED", "ALL", "MINE_ONLY"]);
  });
});

describe("mapScopeToDraw", () => {
  it("컬렉션을 고르면 저장한 표시 범위와 관계없이 내 장소만 그린다 (#571)", () => {
    for (const scope of ["MINE_AND_FEED", "ALL", "MINE_ONLY"] as const) expect(mapScopeToDraw(scope, true)).toBe("MINE_ONLY");
  });
  it("컬렉션을 고르지 않으면 저장한 표시 범위 그대로", () => {
    for (const scope of ["MINE_AND_FEED", "ALL", "MINE_ONLY"] as const) expect(mapScopeToDraw(scope, false)).toBe(scope);
  });
});
