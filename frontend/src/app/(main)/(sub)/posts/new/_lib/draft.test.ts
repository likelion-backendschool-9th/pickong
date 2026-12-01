import { describe, expect, it } from "vitest";
import type { Place } from "@/entities/place";
import {
  allPhotos,
  hasNotes,
  mergeNotes,
  moveStop,
  newPhotoKey,
  photosLeft,
  removeStop,
  saveStop,
  splitContentError,
  summarizeStops,
  toSections,
  type DraftPhoto,
  type DraftStop,
} from "./draft";

const place = (id: string, name: string) => ({ id, name }) as Place;
const cafe = place("cafe", "성수 카페");
const food = place("food", "안양 식당");
const bar = place("bar", "용인 술집");
const photo = (key: string): DraftPhoto => ({ key, url: `/p/${key}.jpg` });
const stop = (key: string, p: Place | null, photos: string[], note = ""): DraftStop => ({ key, place: p, photos: photos.map(photo), note });

// 카페 사진 2장 → 사진 없는 식당 → 술집 사진 1장
const journey = [stop("s1", cafe, ["1", "2"], " 라떼 맛집 "), stop("s2", food, [], "웨이팅 2시간"), stop("s3", bar, ["3"], "  ")];

describe("장소 목록", () => {
  it("사진은 장소 순서 → 고른 순서로 이어짐 (업로드 순서)", () => {
    expect(allPhotos(journey).map((p) => p.key)).toEqual(["1", "2", "3"]);
  });

  it("더 고를 수 있는 사진 수는 게시물 전체 10장 기준, 고치는 장소의 사진은 빼고 셈", () => {
    expect(photosLeft(journey, null)).toBe(7);
    expect(photosLeft(journey, "s1")).toBe(9);
    const full = [stop("a", null, ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10"])];
    expect(photosLeft(full, null)).toBe(0);
  });

  it("저장: 새 장소는 끝에, 같은 key면 그 자리를 바꿈", () => {
    const added = saveStop(journey, stop("s4", null, []));
    expect(added.map((s) => s.key)).toEqual(["s1", "s2", "s3", "s4"]);
    const edited = saveStop(journey, stop("s2", food, ["9"]));
    expect(edited.map((s) => s.key)).toEqual(["s1", "s2", "s3"]);
    expect(edited[1].photos.map((p) => p.key)).toEqual(["9"]);
  });

  it("빼기 · 순서 바꾸기 (범위를 벗어나면 그대로)", () => {
    expect(removeStop(journey, "s2").map((s) => s.key)).toEqual(["s1", "s3"]);
    expect(moveStop(journey, 2, 0).map((s) => s.key)).toEqual(["s3", "s1", "s2"]);
    expect(moveStop(journey, 0, -1)).toBe(journey);
  });

  it("원래 목록은 바꾸지 않음", () => {
    saveStop(journey, stop("s4", null, []));
    moveStop(journey, 2, 0);
    expect(journey.map((s) => s.key)).toEqual(["s1", "s2", "s3"]);
  });
});

describe("newPhotoKey", () => {
  it("부를 때마다 다른 key (장소를 다시 열어 사진을 더 골라도 겹치지 않음)", () => {
    const keys = Array.from({ length: 50 }, newPhotoKey);
    expect(new Set(keys).size).toBe(50);
  });
});

describe("toSections", () => {
  const ids = new Map([["1", 101], ["2", 102], ["3", 103]]);

  it("장소 하나 = 보낼 장소 하나. 본문 다르게를 켜면 장소 본문을 보냄", () => {
    expect(toSections(journey, ids, true)).toEqual([
      { placeId: "cafe", content: "라떼 맛집", mediaFileIds: [101, 102] },
      { placeId: "food", content: "웨이팅 2시간", mediaFileIds: [] },
      { placeId: "bar", content: "", mediaFileIds: [103] },
    ]);
  });

  it("본문 다르게를 끄면 장소 본문은 보내지 않음 (써 둔 게 있어도 null)", () => {
    expect(toSections(journey, ids, false).map((s) => s.content)).toEqual([null, null, null]);
  });

  it("장소 없이 사진만 넣은 줄은 placeId null", () => {
    expect(toSections([stop("x", null, ["1"])], new Map([["1", 7]]), false)).toEqual([{ placeId: null, content: null, mediaFileIds: [7] }]);
  });
});

describe("장소마다 본문 다르게", () => {
  it("모든 장소에 본문이 있어야 함 (공백뿐이면 없는 것)", () => {
    expect(splitContentError(journey)).toBe("장소마다 본문을 써 주세요.");
    expect(splitContentError([stop("a", cafe, [], "글"), stop("b", food, [], "글")])).toBeNull();
  });

  it("끌 때 합치기: 장소 순서대로 빈 줄로 이어 붙이고 빈 본문은 건너뜀", () => {
    expect(mergeNotes(journey)).toBe("라떼 맛집\n\n웨이팅 2시간");
  });

  it("장소 본문이 하나라도 있으면 끌 때 물어봄", () => {
    expect(hasNotes(journey)).toBe(true);
    expect(hasNotes([stop("a", cafe, [], "  ")])).toBe(false);
  });
});

describe("summarizeStops", () => {
  it("장소 이름 · 사진 수, 장소 없음 · 사진 없음도 표시", () => {
    expect(summarizeStops([...journey, stop("x", null, [])])).toBe("성수 카페 사진 2 · 안양 식당 사진 없음 · 용인 술집 사진 1 · 장소 없음 사진 없음");
  });
});
