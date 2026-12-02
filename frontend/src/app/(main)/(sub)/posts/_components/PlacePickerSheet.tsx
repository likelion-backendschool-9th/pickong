"use client";

import { MapPinned } from "lucide-react";
import { useState } from "react";
import type { Place } from "@/entities/place";
import { CustomPlaceFlow } from "@/features/create-custom-place";
import { PlaceSearchPanel } from "@/features/place-search";
import { BottomSheet } from "@/shared/ui/BottomSheet";

/**
 * 항목 하나에 붙일 장소 고르기 시트 (#308): 장소 검색 → (없으면) 지도에서 직접 지정
 * 지도에서 직접 지정할 때는 사진 · 글을 이미 따로 받으므로 장소 설명 · 대표 사진 칸을 숨김
 */
export function PlacePickerSheet({
  open,
  title,
  recent,
  onSelect,
  onClose,
}: {
  open: boolean;
  title: string;
  recent: { place: Place; note: string }[];
  onSelect: (place: Place) => void;
  onClose: () => void;
}) {
  const [custom, setCustom] = useState(false);
  const close = () => {
    setCustom(false);
    onClose();
  };
  const choose = (place: Place) => {
    setCustom(false);
    onSelect(place);
  };

  return (
    <>
      <BottomSheet open={open && !custom} onClose={close} title={title} className="h-[85dvh]">
        {open && !custom && (
          <PlaceSearchPanel
            autoFocus
            recent={recent}
            onSelect={choose}
            footer={
              <button type="button" onClick={() => setCustom(true)} className="flex h-11 items-center gap-2 text-[14px] font-bold text-primary-deep">
                <MapPinned size={17} /> 지도에서 직접 지정 →
              </button>
            }
          />
        )}
      </BottomSheet>
      <BottomSheet open={open && custom} onClose={() => setCustom(false)} title="지도에서 직접 지정" className="h-[92dvh]">
        {open && custom && <CustomPlaceFlow hideDetails onCreated={choose} submitLabel="이 장소로" />}
      </BottomSheet>
    </>
  );
}
