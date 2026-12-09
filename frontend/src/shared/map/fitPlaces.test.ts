import { describe, expect, it } from "vitest";
import { fitPlaces } from "./fitPlaces";

const seongsu = { lat: 37.5446, lng: 127.0525 };
const dunsan = { lat: 36.3504, lng: 127.3845 };

describe("fitPlaces", () => {
  it("장소가 없으면 기본 지역으로 두고 옮기지 않는다", () =>
    expect(fitPlaces([])).toEqual({ center: undefined, focus: null }));

  it("1곳이면 그곳을 중심으로 두고 범위는 맞추지 않는다", () => {
    const view = fitPlaces([{ id: "a", location: dunsan }]);
    expect(view.center).toEqual(dunsan);
    expect(view.focus).toEqual({ key: "a", position: dunsan, bounds: undefined });
  });

  it("여러 곳이 모두 같은 위치면 1곳일 때처럼 범위는 맞추지 않는다", () => {
    const view = fitPlaces([
      { id: "a", location: seongsu },
      { id: "b", location: { ...seongsu } },
    ]);
    expect(view.focus).toEqual({ key: "a,b", position: seongsu, bounds: undefined });
  });

  it("2곳 이상이면 첫 장소에서 시작해 모두 담는 범위에 맞춘다", () => {
    const view = fitPlaces([
      { id: "b", location: dunsan },
      { id: "a", location: seongsu },
    ]);
    expect(view.center).toEqual(dunsan);
    expect(view.focus?.bounds).toEqual({ north: seongsu.lat, south: dunsan.lat, east: dunsan.lng, west: seongsu.lng });
  });

  it("순서만 바꾸면 key가 같고, 장소가 바뀌면 key가 달라진다", () => {
    const a = { id: "a", location: seongsu };
    const b = { id: "b", location: dunsan };
    expect(fitPlaces([a, b]).focus?.key).toBe(fitPlaces([b, a]).focus?.key);
    expect(fitPlaces([a]).focus?.key).not.toBe(fitPlaces([a, b]).focus?.key);
  });
});
