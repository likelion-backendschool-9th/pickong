import { Coffee, Utensils } from "lucide-react";
import { describe, expect, it } from "vitest";
import type { MapMarker } from "../types";
import { MAX_PINS_WITH_TITLE, markerIconKey, planMarkers, syncMarkers, type DrawnMarkerState, type MarkerPlan } from "./markerDiff";

const poi = (id: string, lat = 37.5): MapMarker => ({ id, position: { lat, lng: 127 }, title: id, tone: "poi" });
const place = (id: string, colorToken = "--color-pin-brown", icon = Coffee): MapMarker => ({
  id, position: { lat: 37.5, lng: 127 }, title: id, tone: "place", appearance: { colorToken, icon },
});
const pin = (id: string): MapMarker => ({ id, position: { lat: 37.5, lng: 127 }, title: id, tone: "primary" });

const drawn = (plans: MarkerPlan[]) => new Map<string, DrawnMarkerState>(plans.map((p) => [p.key, { signature: p.signature }]));
const ids = (plans: MarkerPlan[]) => plans.map((p) => p.marker.id);
/** key(JSON) → 마커 id. 테스트의 마커는 id가 겹치지 않습니다. */
const idOf = (key: string) => (JSON.parse(key) as [string, number])[0];
const sync = (current: ReadonlyMap<string, DrawnMarkerState>, after: MarkerPlan[], maxHidden?: number) => {
  const { remove, hide, show, add } = syncMarkers(current, after, maxHidden);
  return { remove: remove.map(idOf), hide: hide.map(idOf), show: show.map(idOf), add: ids(add) };
};
/** 숨김이 없는 경우의 비교: 지우고 다시 그리는 마커만 봅니다 */
const diff = (before: MarkerPlan[], after: MarkerPlan[]) => {
  const { remove, add } = sync(drawn(before), after);
  return { remove, add };
};

describe("planMarkers", () => {
  it("일반 장소는 선택했을 때만 이름표를 보여 준다", () => {
    const [a, b] = planMarkers([poi("a"), poi("b")], "b");
    expect([a.showTitle, b.showTitle]).toEqual([false, true]);
  });

  it("핀이 기준 개수 이하면 모두 이름표를 보여 준다", () => {
    const pins = Array.from({ length: MAX_PINS_WITH_TITLE }, (_, i) => pin(`p${i}`));
    expect(planMarkers(pins, null).every((p) => p.showTitle)).toBe(true);
  });

  it("핀이 기준 개수를 넘으면 선택한 핀만 이름표를 보여 준다", () => {
    const pins = Array.from({ length: MAX_PINS_WITH_TITLE + 1 }, (_, i) => pin(`p${i}`));
    expect(ids(planMarkers(pins, "p2").filter((p) => p.showTitle))).toEqual(["p2"]);
  });

  it("일반 장소는 핀 개수에 세지 않는다", () => {
    const plans = planMarkers([pin("mine"), ...Array.from({ length: 50 }, (_, i) => poi(`x${i}`))], null);
    expect(ids(plans.filter((p) => p.showTitle))).toEqual(["mine"]);
  });

  it("묶음은 핀 개수에 세지 않고 이름표도 보여 주지 않는다", () => {
    const cluster = (id: string): MapMarker => ({ id, position: { lat: 37.5, lng: 127 }, title: id, label: "9", tone: "cluster" });
    const plans = planMarkers([pin("mine"), ...Array.from({ length: 20 }, (_, i) => cluster(`c${i}`))], "c1");
    expect(ids(plans.filter((p) => p.showTitle))).toEqual(["mine"]);
  });

  it("카테고리 원은 핀 개수에 세지 않고, 선택했을 때만 이름표를 보여 준다", () => {
    const plans = planMarkers([pin("mine"), ...Array.from({ length: 20 }, (_, i) => place(`s${i}`))], "s3");
    expect(ids(plans.filter((p) => p.showTitle))).toEqual(["mine", "s3"]);
  });

  it("이름이 없으면 선택해도 이름표를 보여 주지 않는다", () => {
    expect(planMarkers([{ id: "a", position: { lat: 37.5, lng: 127 } }], "a")[0].showTitle).toBe(false);
  });

  it("id가 같은 마커도 key가 겹치지 않는다", () => {
    const keys = planMarkers([pin("a"), pin("a")], null).map((p) => p.key);
    expect(new Set(keys).size).toBe(2);
  });
});

describe("syncMarkers", () => {
  it("내용이 같으면 배열이 새로 만들어져도 다시 그리지 않는다", () => {
    expect(diff(planMarkers([poi("a"), pin("b")], "a"), planMarkers([poi("a"), pin("b")], "a"))).toEqual({
      remove: [],
      add: [],
    });
  });

  it("처음에는 모두 그린다", () => {
    expect(diff([], planMarkers([poi("a"), poi("b")], null))).toEqual({ remove: [], add: ["a", "b"] });
  });

  it("목록에서 빠진 마커는 떼지 않고 숨기고, 새 마커만 추가한다", () => {
    const before = planMarkers([poi("a"), poi("b")], null);
    const after = planMarkers([poi("b"), poi("c")], null);
    expect(sync(drawn(before), after)).toEqual({ remove: [], hide: ["a"], show: [], add: ["c"] });
  });

  it("선택이 바뀌면 이전 · 새 선택 두 개만 다시 그린다", () => {
    const list = Array.from({ length: 1000 }, (_, i) => poi(`x${i}`));
    expect(diff(planMarkers(list, "x1"), planMarkers(list, "x5"))).toEqual({
      remove: ["x1", "x5"],
      add: ["x1", "x5"],
    });
  });

  it("카테고리 색이나 아이콘이 바뀐 원만 다시 그린다", () => {
    const before = planMarkers([place("a"), place("b")], null);
    expect(diff(before, planMarkers([place("a", "--color-pin-orange"), place("b")], null))).toEqual({ remove: ["a"], add: ["a"] });
    expect(diff(before, planMarkers([place("a"), place("b", "--color-pin-brown", Utensils)], null))).toEqual({ remove: ["b"], add: ["b"] });
  });

  it("핀 색이 바뀐 핀만 다시 그린다", () => {
    const colored = (id: string, colorToken: string): MapMarker => ({ ...pin(id), pinColor: { colorToken, textColorToken: "--t" } });
    const before = planMarkers([colored("a", "--lime"), colored("b", "--lime")], null);
    expect(diff(before, planMarkers([colored("a", "--rose"), colored("b", "--lime")], null))).toEqual({ remove: ["a"], add: ["a"] });
  });

  it("모양(원 · 사각형)이나 배지가 바뀐 마커를 다시 그린다", () => {
    const square = (id: string, label?: string): MapMarker => ({ ...place(id), label, appearance: { colorToken: "--c", icon: Coffee, shape: "square" } });
    const before = planMarkers([place("a"), square("b", "3")], null);
    expect(diff(before, planMarkers([square("a"), square("b", "3")], null))).toEqual({ remove: ["a"], add: ["a"] });
    expect(diff(before, planMarkers([place("a"), square("b", "4")], null))).toEqual({ remove: ["b"], add: ["b"] });
  });

  it("아이콘 식별자는 아이콘 이름이고, 아이콘이 없으면 null", () => {
    expect(markerIconKey(place("a"))).toBe("Coffee");
    expect(markerIconKey(poi("a"))).toBeNull();
  });

  it("위치가 바뀐 마커를 다시 그린다", () => {
    expect(diff(planMarkers([poi("a")], null), planMarkers([poi("a", 37.6)], null))).toEqual({
      remove: ["a"],
      add: ["a"],
    });
  });

  it("묶음의 개수가 바뀌면 다시 그린다", () => {
    const cluster = (label: string): MapMarker => ({ id: "c", position: { lat: 37.5, lng: 127 }, label, tone: "cluster" });
    expect(diff(planMarkers([cluster("3")], null), planMarkers([cluster("4")], null))).toEqual({ remove: ["c"], add: ["c"] });
  });

  it("빈 목록이면 모두 숨긴다", () => {
    expect(sync(drawn(planMarkers([poi("a"), pin("b")], null)), [])).toEqual({ remove: [], hide: ["a", "b"], show: [], add: [] });
  });

  it("숨겨 둔 마커가 같은 모습으로 돌아오면 다시 보이고, 새로 만들지 않는다", () => {
    const plans = planMarkers([poi("a"), poi("b")], null);
    const current = drawn(plans);
    current.get(plans[0].key)!.hiddenAt = 1;
    expect(sync(current, plans)).toEqual({ remove: [], hide: [], show: ["a"], add: [] });
  });

  it("숨겨 둔 마커가 다른 모습으로 돌아오면 떼고 새로 만든다", () => {
    const current = drawn(planMarkers([poi("a")], null));
    current.get(planMarkers([poi("a")], null)[0].key)!.hiddenAt = 1;
    expect(sync(current, planMarkers([poi("a", 37.6)], null))).toEqual({ remove: ["a"], hide: [], show: [], add: ["a"] });
  });

  it("숨겨 둔 마커가 계속 목록에 없으면 그대로 둔다", () => {
    const plans = planMarkers([poi("a"), poi("b")], null);
    const current = drawn(plans);
    current.get(plans[0].key)!.hiddenAt = 1;
    expect(sync(current, planMarkers([poi("b")], null))).toEqual({ remove: [], hide: [], show: [], add: [] });
  });

  it("숨긴 마커가 상한을 넘으면 오래 숨긴 것부터 뗀다", () => {
    const plans = planMarkers([poi("a"), poi("b"), poi("c"), poi("d")], null);
    const current = drawn(plans);
    current.get(plans[0].key)!.hiddenAt = 2;
    current.get(plans[1].key)!.hiddenAt = 1;
    // a · b는 이미 숨겨 둠(b가 더 오래됨), c가 새로 빠짐 → 숨긴 마커 3개 중 상한 2개
    expect(sync(current, planMarkers([poi("d")], null), 2)).toEqual({ remove: ["b"], hide: ["c"], show: [], add: [] });
  });

  it("이번에 숨길 마커만으로 상한을 넘으면 넘친 만큼은 숨기지 않고 뗀다", () => {
    const current = drawn(planMarkers([poi("a"), poi("b"), poi("c")], null));
    expect(sync(current, [], 1)).toEqual({ remove: ["a", "b"], hide: ["c"], show: [], add: [] });
  });

  it("저장 장소 1,500개를 한 번에 걸러도 떼지 않고 숨긴다 (#436). 남은 핀은 이름표 기준(6개)을 넘게 둠", () => {
    const list = Array.from({ length: 1500 }, (_, i) => pin(`s${i}`));
    const result = sync(drawn(planMarkers(list, null)), planMarkers(list.slice(0, 10), null));
    expect(result.remove).toEqual([]);
    expect(result.hide).toHaveLength(1490);
    expect(result.add).toEqual([]);
  });
});
