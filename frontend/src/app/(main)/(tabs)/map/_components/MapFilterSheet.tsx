"use client";

import { SlidersHorizontal } from "lucide-react";
import { CATEGORY_LABEL, type PlaceCategory } from "@/entities/place";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Chip, SelectRow } from "@/shared/ui/controls";
import { DEFAULT_MAP_SCOPE, MAP_SCOPE_OPTIONS, type MapScope } from "../_lib/mapScope";

export interface MapFilterValue {
  /** 지도 표시 범위 (#300, 계정에 저장) */
  scope: MapScope;
  category: PlaceCategory | "ALL";
}

/** 적용 중인 필터 수 (필터 버튼의 ‘필터 2’ 표시). 표시 범위는 기본값(내 장소 + 게시물 장소)이 아닐 때만 셉니다 */
export const activeFilterCount = (v: MapFilterValue) => (v.scope !== DEFAULT_MAP_SCOPE ? 1 : 0) + (v.category !== "ALL" ? 1 : 0);

/**
 * 내 지도 필터 패널: 지도 표시 범위 · 카테고리. 고르는 즉시 지도에 반영됩니다.
 * 표시 범위(#300)는 예전 ‘저장한 곳만 보기’ 스위치를 넓힌 것으로, 계정에 저장되어 다음에 열어도 유지됩니다.
 */
export function MapFilterSheet({
  open,
  onClose,
  value,
  onChange,
  categories,
  onEditCategories,
}: {
  open: boolean;
  onClose: () => void;
  value: MapFilterValue;
  onChange: (patch: Partial<MapFilterValue>) => void;
  /** 내 카테고리 칩 설정 (보이는 것 · 순서) */
  categories: PlaceCategory[];
  onEditCategories: () => void;
}) {
  return (
    <BottomSheet open={open} onClose={onClose} title="필터">
      <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
        <div className="border-b border-line pb-3">
          <span className="text-[15px] font-bold">지도에 보일 장소</span>
          <div role="radiogroup" aria-label="지도에 보일 장소" className="-mx-3 mt-1">
            {MAP_SCOPE_OPTIONS.map((option) => (
              <SelectRow
                key={option.value}
                type="radio"
                highlight
                checked={value.scope === option.value}
                onToggle={() => onChange({ scope: option.value })}
                title={option.title}
                description={option.description}
              />
            ))}
          </div>
        </div>

        <div className="mt-4 flex items-center justify-between">
          <span className="text-[15px] font-bold">카테고리</span>
          <button type="button" onClick={onEditCategories} className="inline-flex h-8 items-center gap-1 rounded-full px-2 text-[12px] font-bold text-primary-deep active:bg-accent-soft">
            <SlidersHorizontal size={14} /> 칩 편집
          </button>
        </div>
        <div className="mt-2 flex flex-wrap gap-2">
          <Chip selected={value.category === "ALL"} onClick={() => onChange({ category: "ALL" })}>
            전체
          </Chip>
          {categories.map((c) => (
            <Chip key={c} selected={value.category === c} onClick={() => onChange({ category: c })}>
              {CATEGORY_LABEL[c]}
            </Chip>
          ))}
        </div>

        <div className="mt-6 grid grid-cols-[auto_1fr] gap-2">
          <Button variant="ghost" size="md" disabled={activeFilterCount(value) === 0} onClick={() => onChange({ scope: DEFAULT_MAP_SCOPE, category: "ALL" })}>
            초기화
          </Button>
          <Button size="md" onClick={onClose}>
            완료
          </Button>
        </div>
      </div>
    </BottomSheet>
  );
}
