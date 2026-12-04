import { describe, expect, it } from "vitest";
import type { SavedPlace } from "@/entities/place";
import {
  findSavedCluster,
  layoutSavedPins,
  mapGridCellSize,
  MAX_CELLS_PER_SIDE,
  mercatorLatitude,
  toSavedClusterMarker,
} from "./savedPinClusters";

const saved = (id: string, lat: number, lng: number): SavedPlace =>
  ({ id, place: { id: `p-${id}`, name: id, location: { lat, lng } } }) as unknown as SavedPlace;

/** 성수동 근처 약 3km × 1km 화면 (줌 14 정도) */
const view = { west: 127.03, south: 37.54, east: 127.06, north: 37.55 };
const ids = (list: SavedPlace[]) => list.map((s) => s.id);

describe("mapGridCellSize (백엔드 MapGridPolicy.cellSize와 같은 식)", () => {
  it("긴 변을 최대 칸 수로 나눈 값을 2의 거듭제곱으로 올린다", () => {
    // 가로 0.03도 → 0.003 → 2^-8
    expect(mapGridCellSize({ west: 127.0, south: 37.49, east: 127.03, north: 37.5 })).toBe(2 ** -8);
  });

  it("긴 변은 최대 칸 수의 절반에서 최대 칸 수 사이로 나뉜다", () => {
    for (const width of [0.002, 0.01, 0.0375, 0.1, 1, 30]) {
      const cells = width / mapGridCellSize({ west: 127, south: 37.5, east: 127 + width, north: 37.5 + width / 100 });
      expect(cells).toBeGreaterThanOrEqual(MAX_CELLS_PER_SIDE / 2 - 1e-6);
      expect(cells).toBeLessThanOrEqual(MAX_CELLS_PER_SIDE + 1e-6);
    }
  });

  it("크기가 같은 범위는 지도를 옮겨도 칸 크기가 같다", () => {
    expect(mapGridCellSize({ west: 127.01, south: 37.5, east: 127.04, north: 37.51 })).toBe(
      mapGridCellSize({ west: 127.0, south: 37.49, east: 127.03, north: 37.5 }),
    );
  });

  it("세로가 더 길면 메르카토르 위도 차이로 정한다", () => {
    const tall = { west: 127, south: 37, east: 127.001, north: 38 };
    const height = mercatorLatitude(38) - mercatorLatitude(37);
    expect(mapGridCellSize(tall)).toBe(2 ** Math.ceil(Math.log2(height / MAX_CELLS_PER_SIDE)));
  });

  it("점이나 전 세계 범위에도 0보다 큰 유한한 값을 돌려준다", () => {
    for (const b of [{ west: 127, south: 37, east: 127, north: 37 }, { west: -180, south: -90, east: 180, north: 90 }]) {
      const cell = mapGridCellSize(b);
      expect(cell).toBeGreaterThan(0);
      expect(Number.isFinite(cell)).toBe(true);
    }
  });
});

describe("layoutSavedPins", () => {
  it("지도 범위를 모르면 고정한 핀만 그린다", () => {
    const list = [saved("a", 37.545, 127.04), saved("b", 37.545, 127.05)];
    expect(layoutSavedPins(list, null, 14)).toEqual({ singles: [], clusters: [] });
    expect(ids(layoutSavedPins(list, null, 14, new Set(["b"])).singles)).toEqual(["b"]);
  });

  it("범위 밖 저장 장소는 그리지 않는다", () => {
    const list = [saved("in", 37.545, 127.04), saved("busan", 35.15, 129.06)];
    expect(ids(layoutSavedPins(list, view, 17).singles)).toEqual(["in"]);
  });

  it("범위는 SYSTEM 조회와 같이 소수 셋째 자리(약 100m)까지 바깥쪽으로 넓혀서 본다", () => {
    // 화면 동쪽 끝 127.0595 → 127.060으로 넓힘. 127.0598은 화면 밖이지만 그리고, 127.0605는 그리지 않음
    const screen = { ...view, east: 127.0595 };
    const list = [saved("edge", 37.545, 127.0598), saved("out", 37.545, 127.0605)];
    expect(ids(layoutSavedPins(list, screen, 17).singles)).toEqual(["edge"]);
  });

  it("줌 17 이상이면 같은 칸에 있어도 모두 낱개 핀", () => {
    const list = [saved("a", 37.5451, 127.0401), saved("b", 37.5452, 127.0402)];
    const result = layoutSavedPins(list, view, 17.4);
    expect(ids(result.singles)).toEqual(["a", "b"]);
    expect(result.clusters).toEqual([]);
  });

  it("줌 16 이하면 한 칸에 2곳 이상을 묶고, 혼자 있는 장소는 낱개로 둔다", () => {
    const list = [saved("a", 37.5451, 127.0401), saved("lonely", 37.549, 127.058), saved("b", 37.5452, 127.0402)];
    const result = layoutSavedPins(list, view, 16.9);
    expect(ids(result.singles)).toEqual(["lonely"]);
    expect(result.clusters).toHaveLength(1);
    const [cluster] = result.clusters;
    expect(cluster.count).toBe(2);
    expect(ids(cluster.members)).toEqual(["a", "b"]);
    expect(cluster.location.lat).toBeCloseTo(37.54515, 10);
    expect(cluster.location.lng).toBeCloseTo(127.04015, 10);
    expect(cluster.bounds).toEqual({ north: 37.5452, south: 37.5451, east: 127.0402, west: 127.0401 });
  });

  it("SYSTEM 핀을 숨기는 11 이하 줌에서도 저장 핀은 같은 격자로 묶는다", () => {
    const wide = { west: 126.8, south: 37.4, east: 127.2, north: 37.7 };
    const list = [saved("a", 37.5451, 127.0401), saved("b", 37.5452, 127.0402)];
    const result = layoutSavedPins(list, wide, 10);
    expect(result.singles).toEqual([]);
    expect(result.clusters[0].count).toBe(2);
  });

  it("고정한 핀(선택한 핀)은 묶지 않고, 범위 밖이어도 그린다", () => {
    const list = [saved("a", 37.5451, 127.0401), saved("b", 37.5452, 127.0402), saved("far", 35.15, 129.06)];
    const result = layoutSavedPins(list, view, 14, new Set(["a", "far"]));
    expect(ids(result.singles)).toEqual(["a", "b", "far"]);
    expect(result.clusters).toEqual([]);
  });

  it("같은 축척에서 지도를 조금 옮겨도 같은 칸의 묶음 id가 유지된다", () => {
    const list = [saved("a", 37.5451, 127.0401), saved("b", 37.5452, 127.0402)];
    const moved = { west: view.west + 0.002, south: view.south + 0.001, east: view.east + 0.002, north: view.north + 0.001 };
    expect(layoutSavedPins(list, moved, 14).clusters[0].id).toBe(layoutSavedPins(list, view, 14).clusters[0].id);
  });

  it("시드 회원처럼 저장 장소가 많아도 화면 안 장소만 낱개 · 묶음으로 나눈다 (#436)", () => {
    const list = Array.from({ length: 1500 }, (_, i) => saved(`s${i}`, 37.3 + (i % 50) * 0.01, 126.8 + Math.floor(i / 50) * 0.02));
    const result = layoutSavedPins(list, view, 14);
    const drawn = result.singles.length + result.clusters.reduce((n, c) => n + c.count, 0);
    expect(drawn).toBeLessThan(20);
  });
});

describe("저장 장소 묶음 마커", () => {
  const [cluster] = layoutSavedPins([saved("a", 37.5451, 127.0401), saved("b", 37.5452, 127.0402)], view, 14).clusters;
  const pinColor = { colorToken: "--color-pin-lime", textColorToken: "--color-ink" };

  it("저장 핀 색의 숫자 원으로 그리고, SYSTEM 묶음과 다른 id를 쓴다", () => {
    const marker = toSavedClusterMarker(cluster, pinColor);
    expect(marker).toMatchObject({ tone: "cluster", label: "2", pinColor, title: "저장한 장소 2곳" });
    expect(marker.id.startsWith("saved-cluster:")).toBe(true);
  });

  it("누른 마커 id로 저장 장소 묶음을 찾고, 다른 마커면 null", () => {
    const marker = toSavedClusterMarker(cluster, pinColor);
    expect(findSavedCluster([cluster], marker.id)).toBe(cluster);
    expect(findSavedCluster([cluster], `cluster:${cluster.id}`)).toBeNull();
    expect(findSavedCluster([cluster], "a")).toBeNull();
  });
});
