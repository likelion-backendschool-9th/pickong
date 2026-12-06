"use client";

import { Building2 } from "lucide-react";
import { useState } from "react";
import { PlaceListItem, type MapPlace } from "@/entities/place";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { SearchInput } from "@/shared/ui/form";
import { COMPLEX_BUILDING_LABEL, filterBuildingPlaces, type ComplexBuilding } from "../_lib/complexBuildings";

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
      {/* 다른 건물을 열거나 다시 열면 검색어를 비우려고 건물마다 새로 그림 */}
      {building && <BuildingPlaces key={building.id} places={building.places} onSelect={onSelect} />}
    </BottomSheet>
  );
}

function BuildingPlaces({ places, onSelect }: { places: MapPlace[]; onSelect: (place: MapPlace) => void }) {
  const [query, setQuery] = useState("");
  const found = filterBuildingPlaces(places, query);

  return (
    <div className="pb-[calc(8px+env(safe-area-inset-bottom))]">
      {/* 목록을 내려도 검색창은 머리글 아래에 남김 */}
      <div className="sticky top-0 z-10 bg-bg pb-2">
        <SearchInput
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="이 건물의 장소 검색"
          aria-label="이 건물의 장소 검색"
        />
      </div>
      {found.length === 0 ? (
        <p className="py-8 text-center text-[13px] text-ink-sub">검색 결과가 없어요</p>
      ) : (
        found.map((place) => <PlaceListItem key={place.id} place={place} onClick={() => onSelect(place)} />)
      )}
    </div>
  );
}
