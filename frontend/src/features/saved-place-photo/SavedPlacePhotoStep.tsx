"use client";

import { useSavedPlaces } from "@/entities/place";
import { Button } from "@/shared/ui/Button";
import { Notice, Skeleton } from "@/shared/ui/display";
import { SavedPlacePhotoEditor } from "./SavedPlacePhotoEditor";

/**
 * 장소 직접 추가에서 저장한 뒤 이어지는 사진 단계 (#301). 사진은 꼭 올리지 않아도 됩니다.
 * 저장 응답에는 저장 장소 id가 없어서, 다시 받은 저장 목록에서 이 장소를 찾아 사진을 붙입니다.
 */
export function SavedPlacePhotoStep({ placeId, onDone }: { placeId: string; onDone: () => void }) {
  const { data: saved, isPending, isError } = useSavedPlaces();
  const target = saved?.find((s) => s.place.id === placeId);

  return (
    <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
      <p className="mb-3 text-[13px] text-ink-sub">저장한 장소에 내 사진을 남겨 보세요. 지금 건너뛰어도 내 지도의 선택 관리에서 언제든 올릴 수 있어요.</p>
      {isPending ? (
        <Skeleton className="aspect-[4/3] w-full rounded-card" />
      ) : isError || !target ? (
        <Notice tone="warning">저장한 장소를 찾지 못했어요. 내 지도의 선택 관리에서 사진을 올려 주세요.</Notice>
      ) : (
        <SavedPlacePhotoEditor saved={target} />
      )}
      <Button block variant={target?.photo ? "primary" : "outline"} className="mt-4" onClick={onDone}>
        {target?.photo ? "완료" : "건너뛰기"}
      </Button>
    </div>
  );
}
