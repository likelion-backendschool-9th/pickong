/** 지역 지도 계산. 좌표는 경도와 위도 */
type Ring = [number, number][];

export interface Outline {
  name: string;
  rings: Ring[];
}

/** 위도 36.5도 근처에서 경도 1도가 위도 1도보다 짧은 만큼 줄임 */
const LON_SCALE = Math.cos((36.5 * Math.PI) / 180);

export function toOutline(shape: { name: string; geometry: string }): Outline {
  const geometry = JSON.parse(shape.geometry) as { type: string; coordinates: unknown };
  const polygons = (geometry.type === "Polygon" ? [geometry.coordinates] : geometry.coordinates) as Ring[][];
  return { name: shape.name, rings: polygons.flat() };
}

/** 모든 지역이 width x height 안에 비율을 유지하며 들어가는 SVG path */
export function toPaths(outlines: Outline[], width: number, height: number) {
  const points = outlines.flatMap((o) => o.rings.flat());
  if (points.length === 0) return [];
  let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
  for (const [lon, lat] of points) {
    minX = Math.min(minX, lon * LON_SCALE);
    maxX = Math.max(maxX, lon * LON_SCALE);
    minY = Math.min(minY, lat);
    maxY = Math.max(maxY, lat);
  }
  const scale = Math.min(width / (maxX - minX || 1), height / (maxY - minY || 1));
  const offsetX = (width - (maxX - minX) * scale) / 2;
  const offsetY = (height - (maxY - minY) * scale) / 2;
  const x = (lon: number) => (offsetX + (lon * LON_SCALE - minX) * scale).toFixed(1);
  const y = (lat: number) => (offsetY + (maxY - lat) * scale).toFixed(1);
  return outlines.map((o) => ({
    name: o.name,
    d: o.rings.map((ring) => `M${ring.map(([lon, lat]) => `${x(lon)},${y(lat)}`).join("L")}Z`).join(""),
  }));
}

/** 0이면 0단계, 그 밖에는 최댓값에 대한 비율로 1~4단계 */
export function level(value: number, max: number) {
  return value <= 0 || max <= 0 ? 0 : Math.min(4, Math.ceil((value / max) * 4));
}

/** "서울특별시 마포구" -> "마포구", "경기도 수원시 장안구" -> "수원시 장안구" */
export const shortName = (name: string) => name.split(" ").slice(1).join(" ") || name;
