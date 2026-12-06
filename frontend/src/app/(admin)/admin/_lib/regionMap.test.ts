import { describe, expect, it } from "vitest";
import { timeAgo } from "../_components/Activity";
import { level, shortName, toOutline, toPaths } from "./regionMap";

const square = { name: "서울특별시 마포구", geometry: JSON.stringify({ type: "Polygon", coordinates: [[[126, 37], [127, 37], [127, 38], [126, 37]]] }) };

describe("지역 지도 계산", () => {
  it("Polygon과 MultiPolygon을 같은 모양으로 읽는다", () => {
    const multi = { name: "a", geometry: JSON.stringify({ type: "MultiPolygon", coordinates: [[[[0, 0], [1, 0], [1, 1]]], [[[2, 2], [3, 2], [3, 3]]]] }) };
    expect(toOutline(square).rings).toHaveLength(1);
    expect(toOutline(multi).rings).toHaveLength(2);
  });

  it("그림 영역 안에 들어가고 북쪽이 위로 간다", () => {
    const [{ d }] = toPaths([toOutline(square)], 100, 100);
    const points = d.slice(1, -1).split("L").map((p) => p.split(",").map(Number));
    expect(points.every(([x, y]) => x >= 0 && x <= 100 && y >= 0 && y <= 100)).toBe(true);
    expect(points[2][1]).toBeLessThan(points[1][1]);
    expect(toPaths([], 100, 100)).toEqual([]);
  });

  it("값은 0단계부터 4단계, 지역 이름은 시도를 뺀다", () => {
    expect([level(0, 10), level(1, 10), level(5, 10), level(10, 10), level(3, 0)]).toEqual([0, 1, 2, 4, 0]);
    expect(shortName("경기도 수원시 장안구")).toBe("수원시 장안구");
    expect(shortName("세종특별자치시")).toBe("세종특별자치시");
  });

  it("지난 시간을 분, 시간, 일로 보여 준다", () => {
    const now = Date.parse("2026-12-04T12:00:00Z");
    expect(timeAgo("2026-12-04T11:59:40Z", now)).toBe("방금");
    expect(timeAgo("2026-12-04T11:15:00Z", now)).toBe("45분 전");
    expect(timeAgo("2026-12-04T09:00:00Z", now)).toBe("3시간 전");
    expect(timeAgo("2026-12-02T09:00:00Z", now)).toBe("2일 전");
  });
});
