"use client";

import { Building2 } from "lucide-react";
import { PlaceListItem, type MapPlace } from "@/entities/place";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { COMPLEX_BUILDING_LABEL, type ComplexBuilding } from "../_lib/complexBuildings";

/** 복합 건물(같은 주소 · 좌표의 여러 장소) 안의 장소 목록. 이미 불러온 장소만 보여 주고, 고르면 onSelect로 알립니다. */
export function ComplexBuildingSheet({
  building,
  onClose,
  onSelect,
}: {
  /** null이면 닫힘 */
  building: ComplexBuilding | null;
  onClose: () => void;
  onSelect: (place: MapPlace) => void;
}) {
  return (
    <BottomSheet
      open={!!building}
      onClose={onClose}
      title={building ? building.address : undefined}
      description={
        building ? (
          <span className="inline-flex items-center gap-1">
            <Building2 size={13} aria-hidden />
            {COMPLEX_BUILDING_LABEL} · 장소 {building.places.length.toLocaleString("ko-KR")}곳
          </span>
        ) : undefined
      }
    >
      {building && (
        <div className="pb-[calc(8px+env(safe-area-inset-bottom))]">
          {building.places.map((place) => (
            <PlaceListItem key={place.id} place={place} onClick={() => onSelect(place)} />
          ))}
        </div>
      )}
    </BottomSheet>
  );
}
