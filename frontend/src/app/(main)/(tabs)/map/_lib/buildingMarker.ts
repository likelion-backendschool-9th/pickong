import { Building2 } from "lucide-react";
import type { MapMarker, MarkerAppearance } from "@/shared/map";
import type { ComplexBuilding } from "./complexBuildings";

const BUILDING = "building:";

/**
 * 복합 건물 핀 모습. 카테고리 핀(원)과 구분되도록 둥근 사각형에 건물 아이콘을 그립니다 (place_category_mapping.md 10.7).
 * 색은 globals.css의 --color-pin-complex입니다.
 */
export const COMPLEX_BUILDING_PIN: MarkerAppearance = {
  colorToken: "--color-pin-complex",
  icon: Building2,
  shape: "square",
};

/** 배지에 쓰는 장소 수. 세 자리부터는 99+ */
export const buildingBadge = (count: number) => (count > 99 ? "99+" : String(count));

/** 복합 건물을 지도 마커로 바꿉니다. 배지는 장소 수입니다. */
export const toBuildingMarker = (building: ComplexBuilding): MapMarker => ({
  id: BUILDING + building.id,
  position: building.location,
  title: building.address,
  label: buildingBadge(building.places.length),
  tone: "place",
  appearance: COMPLEX_BUILDING_PIN,
});

/** 누른 마커가 복합 건물이면 그 건물 */
export const findBuilding = (buildings: readonly ComplexBuilding[], markerId: string): ComplexBuilding | null =>
  markerId.startsWith(BUILDING) ? (buildings.find((b) => BUILDING + b.id === markerId) ?? null) : null;

/**
 * 지도에서 강조할 마커 id. 고른 장소가 복합 건물 안에 있으면 그 장소는 따로 그리지 않으므로 건물 마커를 강조합니다.
 *
 * @param selectedId      화면이 고른 마커 id (장소 · 저장 핀 · 없음)
 * @param selectedBuilding 고른 장소가 들어 있는 복합 건물 (없으면 null)
 */
export const markerToHighlight = (selectedId: string | null, selectedBuilding: ComplexBuilding | null): string | null =>
  selectedBuilding ? BUILDING + selectedBuilding.id : selectedId;
