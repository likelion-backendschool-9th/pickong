"use client";

import { MapPinPlus, MapPinCheck } from "lucide-react";
import { useState } from "react";
import { findSavedPlace, useSavedPlaces, type Place, type SavePlacesInput } from "@/entities/place";
import { cn } from "@/shared/lib/cn";
import { SavePlaceSheet } from "./SavePlaceSheet";

/**
 * 장소 하나를 찜콩하는 아이콘 버튼 (목록·지도 카드용).
 * 저장 뒤 이 버튼이 화면에서 사라지는 곳(지도 카드)은 onOpen을 주고 찜콩 시트를 직접 엽니다(#548). 그러면 이 버튼은 시트를 그리지 않습니다.
 */
export function SavePlaceButton({
  place,
  source,
  withLabel,
  className,
  onOpen,
}: {
  place: Place;
  source?: SavePlacesInput["source"];
  withLabel?: boolean;
  className?: string;
  onOpen?: () => void;
}) {
  const [open, setOpen] = useState(false);
  const { data: saved } = useSavedPlaces();
  // 남의 장소를 가져와 복제본으로 저장했어도 원래 장소에서 "찜콩됨" (#509)
  const isSaved = !!findSavedPlace(saved, place.id);
  const Icon = isSaved ? MapPinCheck : MapPinPlus;

  return (
    <>
      <button
        type="button"
        onClick={() => (onOpen ? onOpen() : setOpen(true))}
        aria-label={isSaved ? `${place.name} 찜콩됨 · 컬렉션 변경` : `${place.name} 찜콩하기`}
        className={cn(
          "inline-flex h-11 min-w-11 shrink-0 items-center justify-center gap-1 rounded-full px-2 text-[12px] font-bold active:bg-fill",
          isSaved ? "text-primary-deep" : "text-ink",
          className,
        )}
      >
        <Icon size={22} strokeWidth={1.6} />
        {withLabel && <span>{isSaved ? "찜콩됨" : "찜콩"}</span>}
      </button>
      {!onOpen && <SavePlaceSheet open={open} onClose={() => setOpen(false)} places={[place]} source={source} />}
    </>
  );
}
