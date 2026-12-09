import { describe, expect, it } from "vitest";
import { clampView, cropRect, DEFAULT_VIEW, imagePlacement, MAX_ZOOM, panView, sameView, zoomView } from "./crop";

const portrait = { width: 3000, height: 4000 };
const landscape = { width: 4000, height: 3000 };

describe("cropRect", () => {
  it("세로 사진을 1:1로 자르면 폭은 그대로, 위아래가 같은 만큼 잘린다", () => {
    expect(cropRect(portrait, 1, DEFAULT_VIEW)).toEqual({ x: 0, y: 500, width: 3000, height: 3000 });
  });

  it("가로 사진을 1:1로 자르면 높이는 그대로, 양옆이 잘린다", () => {
    expect(cropRect(landscape, 1, DEFAULT_VIEW)).toEqual({ x: 500, y: 0, width: 3000, height: 3000 });
  });

  it("세로 사진을 맨 위로 올리면 윗부분이 남는다", () => {
    expect(cropRect(portrait, 1, { zoom: 1, x: 0.5, y: 0 })).toEqual({ x: 0, y: 0, width: 3000, height: 3000 });
  });

  it("맨 아래로 내리면 아랫부분이 남는다", () => {
    expect(cropRect(portrait, 1, { zoom: 1, x: 0.5, y: 1 })).toEqual({ x: 0, y: 1000, width: 3000, height: 3000 });
  });

  it("확대하면 보이는 영역이 배율만큼 작아진다", () => {
    expect(cropRect(portrait, 1, { zoom: 2, x: 0.5, y: 0.5 })).toEqual({ x: 750, y: 1250, width: 1500, height: 1500 });
  });

  it("틀 비율이 1이 아니어도 영역은 그 비율이다", () => {
    const rect = cropRect(portrait, 4 / 3, DEFAULT_VIEW);
    expect(rect.width / rect.height).toBeCloseTo(4 / 3);
    expect(rect.width).toBe(3000);
  });

  it("정사각형 사진은 1:1이면 잘리지 않는다", () => {
    expect(cropRect({ width: 1000, height: 1000 }, 1, { zoom: 1, x: 0, y: 1 })).toEqual({ x: 0, y: 0, width: 1000, height: 1000 });
  });
});

describe("clampView", () => {
  it("배율을 1~MAX_ZOOM으로 맞춘다", () => {
    expect(clampView(portrait, 1, { zoom: 0.3, x: 0.5, y: 0.5 }).zoom).toBe(1);
    expect(clampView(portrait, 1, { zoom: 99, x: 0.5, y: 0.5 }).zoom).toBe(MAX_ZOOM);
    expect(clampView(portrait, 1, { zoom: Number.NaN, x: 0.5, y: 0.5 }).zoom).toBe(1);
  });

  it("영역이 사진 밖으로 나가지 않게 가운데를 맞춘다", () => {
    const view = clampView(portrait, 1, { zoom: 1, x: 0, y: -5 });
    // 폭이 꽉 차서 가로로는 움직일 수 없음 → 0.5, 세로는 맨 위 = 영역 반(1500/4000)
    expect(view.x).toBe(0.5);
    expect(view.y).toBeCloseTo(0.375);
  });
});

describe("panView", () => {
  it("사진을 아래로 끌면 윗부분이 보인다 (보이는 영역은 위로)", () => {
    // 틀 폭 300px = 사진 3000px → 화면 1px = 사진 10px. 100px 끌면 사진 1000px = 높이의 0.25
    const view = panView(portrait, 1, DEFAULT_VIEW, 0, 100, 300);
    expect(view.y).toBeCloseTo(0.375);
    expect(cropRect(portrait, 1, view).y).toBeCloseTo(0);
  });

  it("끝을 넘어 끌어도 사진 안에서 멈춘다", () => {
    const view = panView(portrait, 1, DEFAULT_VIEW, 0, -10_000, 300);
    expect(cropRect(portrait, 1, view).y).toBeCloseTo(1000);
  });

  it("확대하면 같은 거리를 끌어도 덜 움직인다 (손가락을 따라감)", () => {
    const zoomed = { zoom: 2, x: 0.5, y: 0.5 };
    const view = panView(portrait, 1, zoomed, 30, 0, 300);
    // 화면 1px = 사진 1500/300 = 5px. 30px → 150px = 폭의 0.05
    expect(view.x).toBeCloseTo(0.45);
  });
});

describe("zoomView", () => {
  it("축소하면 영역이 커져 밖으로 나가지 않게 가운데를 다시 맞춘다", () => {
    const edge = { zoom: 4, x: 0.5, y: 0.1 };
    const view = zoomView(portrait, 1, edge, 1);
    expect(view.zoom).toBe(1);
    expect(cropRect(portrait, 1, view).y).toBeCloseTo(0);
  });
});

describe("imagePlacement", () => {
  it("가운데를 보이면 세로 사진이 틀 위아래로 같은 만큼 넘친다", () => {
    const p = imagePlacement(portrait, 1, DEFAULT_VIEW);
    expect(p.left).toBeCloseTo(0);
    expect(p.width).toBeCloseTo(100);
    expect(p.height).toBeCloseTo((4000 / 3000) * 100);
    expect(p.top).toBeCloseTo((-500 / 3000) * 100);
  });

  it("2배 확대하면 사진이 틀의 2배로 그려진다", () => {
    const p = imagePlacement(landscape, 1, { zoom: 2, x: 0.5, y: 0.5 });
    expect(p.height).toBeCloseTo(200);
  });
});

describe("sameView", () => {
  it("값이 같으면 같은 영역", () => {
    expect(sameView(DEFAULT_VIEW, { zoom: 1, x: 0.5, y: 0.5 })).toBe(true);
    expect(sameView(DEFAULT_VIEW, { zoom: 1, x: 0.5, y: 0.4 })).toBe(false);
  });
});
