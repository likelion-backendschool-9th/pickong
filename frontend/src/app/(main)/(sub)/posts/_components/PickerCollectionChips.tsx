"use client";

import { ChevronDown, ChevronUp } from "lucide-react";
import { useCallback, useId, useState } from "react";
import { CollectionChips, type Collection } from "@/entities/collection";
import { cn } from "@/shared/lib/cn";

/**
 * 장소 고르기의 컬렉션 칩 줄 (#604): 기본은 가로 한 줄(넘치면 가로 스크롤), 끝의 버튼으로 그 자리에서 여러 줄로 펼침.
 * 지도 탭은 헤더 아래로 내려오는 패널(CollectionPanel)이지만, 바텀시트 안이라 시트 안에서 펼칩니다.
 * 펼친 상태에서 칩을 고르면 접습니다. 펼친 칩이 너무 많으면 칩 영역만 스크롤해서 아래 장소 목록이 보이게 둡니다.
 * ‘컬렉션 없음’ 칩은 보이지 않습니다.
 */
export function PickerCollectionChips({
  collections,
  selectedId,
  total,
  onSelect,
}: {
  collections: Collection[];
  selectedId: string;
  total: number | undefined;
  onSelect: (collectionId: string) => void;
}) {
  const [expanded, setExpanded] = useState(false);
  const chipsId = useId();
  // CollectionChips는 memo라 onSelect를 고정합니다
  const pick = useCallback(
    (collectionId: string) => {
      onSelect(collectionId);
      setExpanded(false);
    },
    [onSelect],
  );

  return (
    <div className="flex items-start gap-1 py-2">
      <div id={chipsId} className={cn("flex min-w-0 flex-1", expanded && "max-h-[40dvh] overflow-y-auto overscroll-contain")}>
        <CollectionChips collections={collections} selectedId={selectedId} total={total} onSelect={pick} wrap={expanded} showNone={false} />
      </div>
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        aria-expanded={expanded}
        aria-controls={chipsId}
        aria-label={expanded ? "컬렉션 접기" : "컬렉션 펼치기"}
        className="-mr-2 inline-flex size-9 shrink-0 items-center justify-center rounded-full text-ink-sub active:bg-fill"
      >
        {expanded ? <ChevronUp size={18} /> : <ChevronDown size={18} />}
      </button>
    </div>
  );
}
