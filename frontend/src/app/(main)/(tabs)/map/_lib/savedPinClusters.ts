import { formatClusterCount, quantizePlaceBounds, type PlaceCluster, type SavedPlace } from "@/entities/place";
import { inBounds, type LatLngBounds } from "@/shared/lib/geo";
import type { MapMarker, MarkerPinColor } from "@/shared/map";
import { SYSTEM_ALL_ZOOM } from "./nearbyToShow";

/**
 * 찜콩한(저장한) 장소 핀 묶기 (#437). SYSTEM 장소 핀과 같은 기준입니다.
 * - 줌 17 이상: 모두 낱개 핀
 * - 그보다 작으면: 화면 격자 한 칸에 2곳 이상이면 숫자 원으로 묶고, 혼자면 낱개 핀
 *   (SYSTEM 핀은 11 이하에서 숨기지만, 저장 핀은 사라지면 안 되므로 같은 격자로 계속 묶습니다)
 * 격자는 서버가 SYSTEM 장소를 묶는 것과 같은 식입니다(백엔드 `MapGridPolicy`, `PlaceMapQueryAdapter.groupByGrid`).
 * 범위도 SYSTEM 조회와 같이 바깥쪽으로 넓힌 범위(`quantizePlaceBounds`)를 써서 두 묶음의 칸이 맞습니다.
 * 범위 밖 저장 장소는 그리지 않습니다. 네이버 지도는 마커가 많을수록 마커를 떼고 붙이는 비용이 커지기 때문입니다(#436).
 */

/** 긴 변을 나누는 최대 칸 수. 백엔드 `MapGridPolicy.MAX_CELLS_PER_SIDE`와 같습니다. */
export const MAX_CELLS_PER_SIDE = 10;
/** 메르카토르 투영은 극에서 무한대가 되므로 지도에서 쓰는 한계로 자릅니다. */
const MAX_LATITUDE = 85.05;
/** Java `Double.MIN_NORMAL`. 점 범위에서도 칸 크기가 0이 되지 않게 합니다. */
const DOUBLE_MIN_NORMAL = 2.2250738585072014e-308;

/** 메르카토르 투영 위도(도 단위). 백엔드 SQL의 `degrees(ln(tan(radians(45 + lat / 2))))`와 같습니다. */
export function mercatorLatitude(latitude: number): number {
  return (Math.log(Math.tan(((45 + latitude / 2) * Math.PI) / 180)) * 180) / Math.PI;
}

/**
 * 범위에 맞는 격자 한 칸의 크기(도). 백엔드 `MapGridPolicy.cellSize`와 같은 식입니다.
 * 칸 크기를 2의 거듭제곱으로 맞춰, 같은 축척에서 지도를 옮겨도 묶음이 바뀌지 않습니다.
 */
export function mapGridCellSize({ west, south, east, north }: LatLngBounds): number {
  const clamp = (lat: number) => Math.min(Math.max(lat, -MAX_LATITUDE), MAX_LATITUDE);
  const width = east - west;
  const height = mercatorLatitude(clamp(north)) - mercatorLatitude(clamp(south));
  const cell = Math.max(Math.max(width, height) / MAX_CELLS_PER_SIDE, DOUBLE_MIN_NORMAL);
  // Java의 Math.log(cell) / Math.log(2)와 같은 계산으로 맞춥니다(2의 거듭제곱 경계에서 Math.log2와 다를 수 있음).
  return 2 ** Math.ceil(Math.log(cell) / Math.log(2));
}

/** 저장 장소 묶음. 겹친 장소 목록을 바로 보여 줄 수 있도록 묶인 저장 장소를 함께 둡니다. */
export interface SavedPinCluster extends PlaceCluster {
  members: SavedPlace[];
}

export interface SavedPinLayout {
  /** 낱개로 그릴 저장 장소 (받은 순서) */
  singles: SavedPlace[];
  clusters: SavedPinCluster[];
}

/**
 * 저장 장소를 낱개 핀과 묶음으로 나눕니다.
 * `keepIds`(저장 장소 id)는 범위 · 묶음과 관계없이 낱개로 둡니다. 선택한 핀이나 검색에서 고른 장소가 묶음에 숨지 않게 합니다.
 * 범위를 아직 모르면(지도가 뜨기 전) 고정한 핀만 그립니다.
 */
export function layoutSavedPins(
  saved: readonly SavedPlace[],
  bounds: LatLngBounds | null,
  zoom: number,
  keepIds: ReadonlySet<string> = new Set(),
): SavedPinLayout {
  if (!bounds) {
    return { singles: saved.filter((s) => keepIds.has(s.id)), clusters: [] };
  }
  const area = quantizePlaceBounds(bounds);
  const shown = saved.filter((s) => keepIds.has(s.id) || inBounds(s.place.location, area));
  if (Math.floor(zoom) >= SYSTEM_ALL_ZOOM) {
    return { singles: shown, clusters: [] };
  }

  const cell = mapGridCellSize(area);
  const exponent = Math.log2(cell);
  const cells = new Map<string, SavedPlace[]>();
  for (const s of shown) {
    if (keepIds.has(s.id)) continue;
    const { lat, lng } = s.place.location;
    const key = `${exponent}:${Math.floor(lng / cell)}:${Math.floor(mercatorLatitude(lat) / cell)}`;
    const members = cells.get(key);
    if (members) members.push(s);
    else cells.set(key, [s]);
  }

  const grouped = new Set<string>();
  const clusters: SavedPinCluster[] = [];
  for (const [key, members] of cells) {
    if (members.length < 2) continue;
    for (const m of members) grouped.add(m.id);
    clusters.push(toCluster(key, members));
  }
  return { singles: shown.filter((s) => !grouped.has(s.id)), clusters };
}

function toCluster(key: string, members: SavedPlace[]): SavedPinCluster {
  let lat = 0;
  let lng = 0;
  let north = -Infinity;
  let south = Infinity;
  let east = -Infinity;
  let west = Infinity;
  for (const { place } of members) {
    const p = place.location;
    lat += p.lat;
    lng += p.lng;
    north = Math.max(north, p.lat);
    south = Math.min(south, p.lat);
    east = Math.max(east, p.lng);
    west = Math.min(west, p.lng);
  }
  return {
    id: key,
    location: { lat: lat / members.length, lng: lng / members.length },
    count: members.length,
    bounds: { north, south, east, west },
    members,
  };
}

const SAVED_CLUSTER = "saved-cluster:";

/** 저장 장소 묶음을 숫자 원 마커로 바꿉니다. SYSTEM 묶음(진한 회색)과 구분되도록 저장 핀 색으로 칠합니다. */
export const toSavedClusterMarker = (cluster: SavedPinCluster, pinColor: MarkerPinColor): MapMarker => ({
  id: SAVED_CLUSTER + cluster.id,
  position: cluster.location,
  label: formatClusterCount(cluster.count),
  title: `저장한 장소 ${cluster.count.toLocaleString("ko-KR")}곳`,
  tone: "cluster",
  pinColor,
});

/** 누른 마커가 저장 장소 묶음이면 그 묶음 */
export const findSavedCluster = (clusters: readonly SavedPinCluster[], markerId: string): SavedPinCluster | null =>
  markerId.startsWith(SAVED_CLUSTER) ? (clusters.find((c) => SAVED_CLUSTER + c.id === markerId) ?? null) : null;
