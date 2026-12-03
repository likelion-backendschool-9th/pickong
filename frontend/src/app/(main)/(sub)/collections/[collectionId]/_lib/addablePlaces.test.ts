import { describe, expect, it } from "vitest";
import { addablePlaces } from "./addablePlaces";

const saved = (id: string, name: string, region: string | null = null) => ({ id: `s-${id}`, place: { id, name, region } });
const list = [saved("a", "모모 커피", "성수"), saved("b", "Blue Bottle", "삼청"), saved("c", "성수 베이글", null)];

describe("addablePlaces", () => {
  it("이미 담긴 장소는 뺀다", () => {
    expect(addablePlaces(list, new Set(["a"]), "").map((s) => s.place.id)).toEqual(["b", "c"]);
  });

  it("검색어로 이름 · 지역을 거르고, 대소문자 · 앞뒤 공백은 무시한다", () => {
    expect(addablePlaces(list, new Set(), " 성수 ").map((s) => s.place.id)).toEqual(["a", "c"]);
    expect(addablePlaces(list, new Set(), "blue").map((s) => s.place.id)).toEqual(["b"]);
  });

  it("지역이 없어도 이름으로 찾는다", () => {
    expect(addablePlaces(list, new Set(["a"]), "베이글").map((s) => s.place.id)).toEqual(["c"]);
  });
});
