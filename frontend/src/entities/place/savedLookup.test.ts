import { describe, expect, it } from "vitest";
import { findSavedPlace, savedPlacesByPlaceId } from "./savedLookup";

const row = (id: string, placeId: string, copiedFromPlaceId: string | null = null) =>
  ({ id, place: { id: placeId }, copiedFromPlaceId }) as { id: string; place: { id: string }; copiedFromPlaceId: string | null };

describe("findSavedPlace (#509)", () => {
  it("장소 id로 찾는다", () => {
    expect(findSavedPlace([row("1", "p-a"), row("2", "p-b")], "p-b")?.id).toBe("2");
  });

  it("남의 장소를 가져와 만든 복제본은 원본 id로도 찾는다", () => {
    expect(findSavedPlace([row("1", "copy-1", "origin-1")], "origin-1")?.id).toBe("1");
  });

  it("그 장소 자체를 저장한 기록이 복제본보다 먼저다", () => {
    expect(findSavedPlace([row("1", "copy-1", "p-a"), row("2", "p-a")], "p-a")?.id).toBe("2");
  });

  it("없거나 목록을 아직 못 받았으면 undefined", () => {
    expect(findSavedPlace([row("1", "p-a")], "p-x")).toBeUndefined();
    expect(findSavedPlace(undefined, "p-a")).toBeUndefined();
  });
});

describe("savedPlacesByPlaceId (#509)", () => {
  it("장소 id와 원본 id 모두로 찾고, 같은 id면 그 장소 자체를 저장한 기록이 이긴다", () => {
    const map = savedPlacesByPlaceId([row("1", "copy-1", "origin-1"), row("2", "copy-2", "p-a"), row("3", "p-a")]);

    expect(map.get("copy-1")?.id).toBe("1");
    expect(map.get("origin-1")?.id).toBe("1");
    expect(map.get("p-a")?.id).toBe("3");
    expect(map.get("copy-2")?.id).toBe("2");
  });
});
