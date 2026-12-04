import { describe, expect, it } from "vitest";
import { roundSearchCenter } from "./searchCenter";

describe("roundSearchCenter", () => {
  it("소수 셋째 자리로 반올림해 가까운 위치는 같은 값이 됨", () => {
    expect(roundSearchCenter({ lat: 37.54321, lng: 127.05678 })).toEqual({ lat: 37.543, lng: 127.057 });
    expect(roundSearchCenter({ lat: 37.5431, lng: 127.0568 })).toEqual(roundSearchCenter({ lat: 37.54349, lng: 127.05651 }));
  });

  it("중심이 없거나 숫자가 아니면 null (좌표 없이 검색)", () => {
    expect(roundSearchCenter(null)).toBeNull();
    expect(roundSearchCenter(undefined)).toBeNull();
    expect(roundSearchCenter({ lat: Number.NaN, lng: 127 })).toBeNull();
  });
});
