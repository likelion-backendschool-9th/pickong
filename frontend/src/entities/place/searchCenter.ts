import type { LatLng } from "@/shared/lib/geo";

/**
 * 장소 검색에 함께 보낼 지도 중심 (#430). 소수 셋째 자리(약 100m)로 반올림합니다.
 * 지도를 조금 움직일 때마다 검색 캐시가 갈리지 않게, 같은 동네에서는 같은 값이 되도록 합니다.
 * 서버는 거리를 1km 단위로 묶어 정렬하므로(#521) 이 정도 오차는 결과 순서에 거의 영향이 없습니다.
 */
export function roundSearchCenter(center: LatLng | null | undefined): LatLng | null {
  if (!center || !Number.isFinite(center.lat) || !Number.isFinite(center.lng)) return null;
  const round = (value: number) => Math.round(value * 1000) / 1000;
  return { lat: round(center.lat), lng: round(center.lng) };
}
