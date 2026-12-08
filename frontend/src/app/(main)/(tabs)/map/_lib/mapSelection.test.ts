import { describe, expect, it } from "vitest";
import { POI, selectionAfterSave } from "./mapSelection";

const saved = (id: string, placeId: string, copiedFromPlaceId: string | null = null) => ({
  id,
  place: { id: placeId },
  copiedFromPlaceId,
});

describe("selectionAfterSave (#548)", () => {
  it("고른 공개 장소를 찜콩하면 선택을 내 저장 기록으로 옮긴다", () => {
    expect(selectionAfterSave(POI + "p1", [saved("s1", "p1")])).toBe("s1");
  });

  it("남의 장소를 저장해 복제본이 생겨도 원본 id로 찾아 옮긴다 (#509)", () => {
    expect(selectionAfterSave(POI + "shared-1", [saved("s9", "copy-1", "shared-1")])).toBe("s9");
  });

  it("아직 저장하지 않은 공개 장소는 그대로 둔다", () => {
    expect(selectionAfterSave(POI + "p1", [saved("s2", "p2")])).toBeNull();
    expect(selectionAfterSave(POI + "p1", undefined)).toBeNull();
  });

  it("이미 내 저장 장소를 골랐거나 고른 것이 없으면 그대로 둔다", () => {
    expect(selectionAfterSave("s1", [saved("s1", "p1")])).toBeNull();
    expect(selectionAfterSave(null, [saved("s1", "p1")])).toBeNull();
  });
});
