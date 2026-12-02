import { describe, expect, it } from "vitest";
import { DEFAULT_MAP_SCOPE, MAP_SCOPE_OPTIONS, mapLayers, searchesMineOnly, toMapScope } from "./mapScope";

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
