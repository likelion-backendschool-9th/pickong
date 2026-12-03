import { describe, expect, it } from "vitest";
import type { Place } from "@/entities/place";
import { matchPlaces } from "./matchPlaces";

const place = (id: string, name: string, region: string, address = "", category = "CAFE") =>
  ({ id, name, region, address, category }) as unknown as Place;

describe("matchPlaces", () => {
  const list = [place("a", "Salt Coffee", "성수동", "서울 성동구 연무장길"), place("b", "남소관", "강남", "", "RESTAURANT")];

  it("검색어가 없으면 전부", () => {
    expect(matchPlaces(list, "  ")).toBe(list);
  });

  it("이름 · 지역 · 주소를 대소문자 없이 찾는다", () => {
    expect(matchPlaces(list, "salt").map((p) => p.id)).toEqual(["a"]);
    expect(matchPlaces(list, "강남").map((p) => p.id)).toEqual(["b"]);
    expect(matchPlaces(list, "연무장").map((p) => p.id)).toEqual(["a"]);
  });

  it("낱말이 모두 들어 있어야 한다", () => {
    expect(matchPlaces(list, "성수 coffee").map((p) => p.id)).toEqual(["a"]);
    expect(matchPlaces(list, "성수 남소관")).toEqual([]);
  });
});
