import type { MapMarker } from "../types";

/** 강조 핀이 이 개수 이하면 선택하지 않아도 이름표를 보여 줍니다. */
export const MAX_PINS_WITH_TITLE = 6;

/** 지도에 그릴 마커 하나의 최종 모습 */
export interface MarkerPlan {
  /** 같은 id가 여러 번 들어와도 겹치지 않는 식별자 */
  key: string;
  /** 모습이 같으면 같은 값. 이 값이 달라진 마커만 다시 그립니다. */
  signature: string;
  marker: MapMarker;
  selected: boolean;
  showTitle: boolean;
}

/** 강조 핀인지 (일반 장소 점 · 종류별 원 · 묶음은 핀 개수에 세지 않습니다) */
const isPin = (m: MapMarker) => m.tone !== "poi" && m.tone !== "cluster" && m.tone !== "place";

/** 아이콘 식별자. 모습 비교와 아이콘 원본 찾기에 씁니다. */
export const markerIconKey = (m: MapMarker): string | null => m.appearance?.icon.displayName ?? null;

/** 마커 목록과 선택 상태로 각 마커의 최종 모습을 계산합니다. */
export function planMarkers(markers: readonly MapMarker[], selectedId: string | null | undefined): MarkerPlan[] {
  const pinCount = markers.reduce((n, m) => (isPin(m) ? n + 1 : n), 0);
  const seen = new Map<string, number>();

  return markers.map((marker) => {
    const order = seen.get(marker.id) ?? 0;
    seen.set(marker.id, order + 1);

    const selected = marker.id === selectedId;
    const showTitle =
      !!marker.title &&
      marker.tone !== "cluster" &&
      (selected || (isPin(marker) && pinCount <= MAX_PINS_WITH_TITLE));

    return {
      key: JSON.stringify([marker.id, order]),
      signature: JSON.stringify([
        marker.position.lat,
        marker.position.lng,
        marker.tone ?? null,
        marker.label ?? null,
        marker.title ?? null,
        marker.appearance?.colorToken ?? null,
        marker.appearance?.shape ?? null,
        markerIconKey(marker),
        marker.pinColor?.colorToken ?? null,
        marker.pinColor?.textColorToken ?? null,
        selected,
        showTitle,
      ]),
      marker,
      selected,
      showTitle,
    };
  });
}

/**
 * 숨겨 둔 마커를 이 개수까지만 남깁니다. 넘으면 오래 숨긴 것부터 지도에서 뗍니다.
 * 저장 장소를 검색어로 거르면 한 번에 1,500개 넘게 숨길 수 있어(시드 회원) 그보다 넉넉하게 둡니다.
 */
export const MAX_HIDDEN_MARKERS = 2_000;

/** 지도에 올려 둔 마커의 상태. `hiddenAt`이 있으면 숨겨 둔 마커이고, 값은 숨긴 순서입니다. */
export interface DrawnMarkerState {
  signature: string;
  hiddenAt?: number | null;
}

/**
 * 지도에 있는 마커와 새 목록을 비교해 할 일을 정합니다 (#436).
 * - remove: 지도에서 뗄 마커. 모습이 바뀌었거나, 숨겨 둔 마커가 `maxHidden`을 넘은 경우
 * - hide: 새 목록에 없어진 마커. 떼지 않고 숨깁니다
 * - show: 숨겨 둔 마커 중 같은 모습으로 다시 목록에 들어온 마커
 * - add: 새로 만들 마커 (처음이거나 모습이 바뀐 마커)
 *
 * 네이버 지도는 마커를 뗄 때(`setMap(null)`) 지도에 붙은 연결을 훑어서, 많이 떼면 1초 넘게 멈춥니다.
 * 숨기기는 이 비용이 없으므로 없어진 마커는 숨겨 두었다가 다시 쓰고, 너무 많이 쌓이면 오래된 것부터 뗍니다.
 * 모습이 바뀐 마커는 remove와 add에 모두 들어갑니다.
 */
export function syncMarkers(
  current: ReadonlyMap<string, DrawnMarkerState>,
  next: readonly MarkerPlan[],
  maxHidden = MAX_HIDDEN_MARKERS,
): { remove: string[]; hide: string[]; show: string[]; add: MarkerPlan[] } {
  const nextSignatures = new Map(next.map((plan) => [plan.key, plan.signature]));
  const remove: string[] = [];
  const show: string[] = [];
  let hide: string[] = [];
  /** 이미 숨겨 둔 채 남는 마커 [key, 숨긴 순서] */
  const stillHidden: [string, number][] = [];
  for (const [key, { signature, hiddenAt }] of current) {
    const hidden = hiddenAt != null;
    const nextSignature = nextSignatures.get(key);
    if (nextSignature === undefined) {
      if (hidden) stillHidden.push([key, hiddenAt]);
      else hide.push(key);
    } else if (nextSignature !== signature) {
      remove.push(key);
    } else if (hidden) {
      show.push(key);
    }
  }
  const add = next.filter((plan) => current.get(plan.key)?.signature !== plan.signature);

  // 숨긴 마커가 너무 많으면 오래 숨긴 것부터 뗍니다. 이번에 숨기는 마커가 가장 최근입니다.
  let over = stillHidden.length + hide.length - maxHidden;
  if (over > 0) {
    stillHidden.sort((a, b) => a[1] - b[1]);
    const evicted = stillHidden.slice(0, over).map(([key]) => key);
    remove.push(...evicted);
    over -= evicted.length;
    if (over > 0) {
      remove.push(...hide.slice(0, over));
      hide = hide.slice(over);
    }
  }
  return { remove, hide, show, add };
}
