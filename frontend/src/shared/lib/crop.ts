/**
 * 사진 자르기 계산: 정해진 비율 틀 안에서 사진을 끌어 위치를 맞추고, 그 영역만 잘라 올림
 * React · 브라우저 없이 쓰는 순수 함수라 바로 옆에서 테스트함 (crop.test.ts)
 */

/** 사진 크기 (px). 회전 정보(EXIF)를 적용한 뒤의 크기 */
export interface Size {
  width: number;
  height: number;
}

/**
 * 틀에 보이는 영역
 * - zoom: 1이면 틀을 꽉 채우는 가장 큰 영역, 2면 그 절반 폭만 보임(확대)
 * - x · y: 보이는 영역의 가운데. 사진 폭 · 높이 대비 0~1 (0.5, 0.5가 사진 가운데)
 * 비율로 들고 있어서 미리보기 사진과 올릴 때 다시 읽은 사진의 해상도가 달라도 같은 영역이 됨
 */
export interface CropView {
  zoom: number;
  x: number;
  y: number;
}

/** 자를 영역 (사진 px) */
export interface CropRect {
  x: number;
  y: number;
  width: number;
  height: number;
}

/** 처음 보여 줄 영역: 가운데를 틀에 꽉 차게 */
export const DEFAULT_VIEW: CropView = { zoom: 1, x: 0.5, y: 0.5 };

/** 가장 크게 확대하는 배율. 1440px 사진을 4배로 키우면 360px 영역이라 더 키우면 흐려짐 */
export const MAX_ZOOM = 4;

const clamp = (value: number, min: number, max: number) => Math.min(max, Math.max(min, value));

/** zoom 1에서 틀(가로/세로 = aspect)을 채우는 가장 큰 영역 크기: 긴 쪽이 잘리고 짧은 쪽은 사진 끝까지 */
function coverSize(size: Size, aspect: number): Size {
  return size.width / size.height > aspect
    ? { width: size.height * aspect, height: size.height }
    : { width: size.width, height: size.width / aspect };
}

/** 배율을 1~MAX_ZOOM으로, 가운데를 영역이 사진 밖으로 나가지 않는 범위로 맞춤 */
export function clampView(size: Size, aspect: number, view: CropView): CropView {
  const zoom = clamp(Number.isFinite(view.zoom) ? view.zoom : 1, 1, MAX_ZOOM);
  const cover = coverSize(size, aspect);
  const halfX = cover.width / zoom / 2 / size.width;
  const halfY = cover.height / zoom / 2 / size.height;
  return { zoom, x: clamp(view.x, halfX, 1 - halfX), y: clamp(view.y, halfY, 1 - halfY) };
}

/** 보이는 영역을 사진 px로. 언제나 틀 비율이고 사진 안에 들어옴 */
export function cropRect(size: Size, aspect: number, view: CropView): CropRect {
  const v = clampView(size, aspect, view);
  const cover = coverSize(size, aspect);
  const width = cover.width / v.zoom;
  const height = cover.height / v.zoom;
  return { x: v.x * size.width - width / 2, y: v.y * size.height - height / 2, width, height };
}

/**
 * 틀을 손가락으로 끈 만큼 옮김. 사진이 손가락을 따라가야 해서 보이는 영역은 반대로 움직임
 * @param dx, dy     화면에서 끈 거리 (px)
 * @param frameWidth 화면의 틀 폭 (px)
 */
export function panView(size: Size, aspect: number, view: CropView, dx: number, dy: number, frameWidth: number): CropView {
  const rect = cropRect(size, aspect, view);
  // 화면 1px = 사진 rect.width / frameWidth px
  const perPixel = rect.width / frameWidth;
  return clampView(size, aspect, {
    zoom: view.zoom,
    x: view.x - (dx * perPixel) / size.width,
    y: view.y - (dy * perPixel) / size.height,
  });
}

/** 배율만 바꿈 (가운데는 그대로, 범위를 넘으면 맞춤) */
export function zoomView(size: Size, aspect: number, view: CropView, zoom: number): CropView {
  return clampView(size, aspect, { ...view, zoom });
}

/** 같은 영역인지 (다시 자를 필요가 있는지 판단) */
export function sameView(a: CropView, b: CropView): boolean {
  const near = (p: number, q: number) => Math.abs(p - q) < 1e-6;
  return near(a.zoom, b.zoom) && near(a.x, b.x) && near(a.y, b.y);
}

/**
 * 틀 안에서 사진을 그릴 위치 · 크기 (틀 대비 %). 틀 비율이 aspect일 때 보이는 영역이 틀에 꼭 맞게 들어감
 * width · left는 틀 폭, height · top은 틀 높이 기준 %
 */
export function imagePlacement(size: Size, aspect: number, view: CropView): { left: number; top: number; width: number; height: number } {
  const rect = cropRect(size, aspect, view);
  return {
    left: (-rect.x / rect.width) * 100,
    top: (-rect.y / rect.height) * 100,
    width: (size.width / rect.width) * 100,
    height: (size.height / rect.height) * 100,
  };
}
