import { describe, expect, it } from "vitest";
import { routePath } from "./route";
import type { RouteLeg } from "./types";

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
