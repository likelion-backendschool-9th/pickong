"use client";

import { BottomSheet } from "@/shared/ui/BottomSheet";
import { CollectionAddStep } from "./CollectionAddStep";

/**
 * 이미 내 지도에 있는 장소를 컬렉션에 담는 시트 (#548).
 * 지도 · 장소 상세의 찜콩 버튼(PlaceSaveToggle)이 저장 직후에, 장소 상세의 "컬렉션에 담기"가 나중에 엽니다.
 */
export function CollectionAddSheet({
  open,
  onClose,
  place,
  title = "컬렉션에도 담을까요?",
}: {
  open: boolean;
  onClose: () => void;
  place: { id: string; name: string };
  title?: string;
}) {
  return (
    <BottomSheet open={open} onClose={onClose} title={title}>
      {open && (
        <div className="pb-[env(safe-area-inset-bottom)]">
          <p className="mb-4 text-[13px] text-ink-sub">{place.name} · 내 지도에 있어요</p>
          <CollectionAddStep placeIds={[place.id]} onDone={onClose} />
        </div>
      )}
    </BottomSheet>
  );
}
