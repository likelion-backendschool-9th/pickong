import { describe, expect, it } from "vitest";
import type { Place } from "@/entities/place";
import { estimateTravelMinutes } from "@/shared/lib/geo";
import { planRoute, routePath } from "./route";
import type { PlanItem, RouteLeg } from "./types";

const leg = (path: [number, number][], estimated = false): RouteLeg => ({
  fromItemId: "a",
  toItemId: "b",
  minutes: 5,
  meters: 300,
  estimated,
  path: path.map(([lat, lng]) => ({ lat, lng })),
});

describe("routePath", () => {
  it("구간 경로를 이어 한 줄로, 맞닿는 점은 한 번만", () => {
    expect(
      routePath([
        leg([
          [37.5, 127.0],
          [37.501, 127.002],
          [37.5, 127.005],
        ]),
        leg(
          [
            [37.5, 127.005],
            [37.5, 127.01],
          ],
          true,
        ),
      ]),
    ).toEqual([
      { lat: 37.5, lng: 127.0 },
      { lat: 37.501, lng: 127.002 },
      { lat: 37.5, lng: 127.005 },
      { lat: 37.5, lng: 127.01 },
    ]);
  });

  it("구간이 없으면 빈 배열", () => {
    expect(routePath([])).toEqual([]);
  });
});

const item = (id: string, lat: number, lng: number): PlanItem => ({
  id,
  place: { id: `p-${id}`, name: id, location: { lat, lng } } as unknown as Place,
  fixedTime: null,
  visited: false,
});

describe("planRoute (#418)", () => {
  const a = item("a", 37.5, 127.0);
  const b = item("b", 37.5, 127.005);
  const c = item("c", 37.5, 127.01);
  const walkedAB: RouteLeg = {
    fromItemId: "a",
    toItemId: "b",
    minutes: 9,
    meters: 650,
    estimated: false,
    path: [
      { lat: 37.5, lng: 127.0 },
      { lat: 37.501, lng: 127.002 },
      { lat: 37.5, lng: 127.005 },
    ],
  };

  it("저장한 도보 구간이 있는 쌍은 그 시간 · 길, 없는 쌍은 직선 어림", () => {
    const route = planRoute([a, b, c], [walkedAB]);
    expect(route.segments.map((s) => [s.minutes, s.walked])).toEqual([
      [9, true],
      [estimateTravelMinutes(b.place.location, c.place.location), false],
    ]);
    expect(route.path).toHaveLength(4);
    expect(route.totalMinutes).toBe(9 + estimateTravelMinutes(b.place.location, c.place.location));
    expect([route.allWalked, route.anyWalked]).toEqual([false, true]);
  });

  it("순서를 막 바꿔 구간이 거꾸로면 길을 뒤집어 씀", () => {
    const route = planRoute([b, a], [walkedAB]);
    expect(route.segments[0].walked).toBe(true);
    expect(route.path[0]).toEqual({ lat: 37.5, lng: 127.005 });
  });

  it("모든 쌍이 도보면 allWalked, 장소가 1곳이면 구간 없음", () => {
    expect(planRoute([a, b], [walkedAB]).allWalked).toBe(true);
    expect(planRoute([a], [])).toMatchObject({ segments: [], totalMinutes: 0, allWalked: false });
  });
});
