import { describe, expect, it } from "vitest";
import { collectionPlaceIds, describeSaveResult, uniquePlaceIds } from "./model";

describe("uniquePlaceIds", () => {
  it("사진 2·3에 같은 장소가 있어도 한 번만 남기고, 장소 없는 사진은 제외한다", () => {
    expect(uniquePlaceIds(["onyu", "momo", "momo", "forest", null])).toEqual(["onyu", "momo", "forest"]);
  });
});

describe("describeSaveResult", () => {
  it("새로 저장한 장소와 이미 저장된 장소를 구분해서 알려준다", () => {
    expect(describeSaveResult({ createdPlaceIds: ["momo", "forest"], linkedPlaceIds: ["onyu"] })).toEqual({
      message: "장소 3곳 저장 완료",
      detail: "새로 저장 2곳 · 이미 저장된 장소 1곳",
    });
  });
  it("장소 하나는 새로 저장했는지, 이미 내 지도에 있었는지 알려준다", () => {
    expect(describeSaveResult({ createdPlaceIds: ["onyu"], linkedPlaceIds: [] }).message).toBe("내 지도에 저장했어요");
    expect(describeSaveResult({ createdPlaceIds: [], linkedPlaceIds: ["onyu"] }).message).toBe("이미 내 지도에 있어요");
  });
});

describe("collectionPlaceIds", () => {
  const saved = [
    { place: { id: "onyu" }, copiedFromPlaceId: null },
    { place: { id: "copy-of-theirs" }, copiedFromPlaceId: "theirs" },
  ];

  it("내가 저장한 장소는 그 id 그대로 보낸다", () => {
    expect(collectionPlaceIds(saved, ["onyu"])).toEqual(["onyu"]);
  });

  it("남의 장소를 가져와 저장했으면 원래 id 대신 내 복제본 id를 보낸다 (#509)", () => {
    expect(collectionPlaceIds(saved, ["theirs"])).toEqual(["copy-of-theirs"]);
  });

  it("저장 기록이 없는 장소는 빼고, 원래 id와 복제본 id가 함께 와도 한 번만 보낸다", () => {
    expect(collectionPlaceIds(saved, ["missing", "theirs", "copy-of-theirs", "onyu"])).toEqual(["copy-of-theirs", "onyu"]);
  });
});
