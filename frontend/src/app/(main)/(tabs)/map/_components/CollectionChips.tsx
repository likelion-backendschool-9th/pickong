"use client";

import { memo } from "react";
import type { Collection } from "@/entities/collection";
import { Chip } from "@/shared/ui/controls";

/**
 * 내 지도 상단의 컬렉션 칩 줄: 전체 / 컬렉션마다 하나 / 컬렉션 없음.
 * 전체 칩은 저장한 장소 수, 컬렉션 칩은 서버가 준 컬렉션 장소 수(placeCount, 컬렉션 탭 카드와 같은 값)를 붙입니다 (#572).
 * 컬렉션이 많으면 칩도 많으므로 memo로 감싸, 검색어를 입력할 때마다 다시 그리지 않습니다(#436).
 * 그러려면 `onSelect`는 부모가 useCallback 등으로 고정해서 넘겨야 합니다.
 */
export const CollectionChips = memo(function CollectionChips({
  collections,
  selectedId,
  total,
  onSelect,
}: {
  collections: Collection[];
  /** 고른 컬렉션 id. 전체는 "ALL", 컬렉션 없음은 "NONE" */
  selectedId: string;
  /** 저장한 장소 수. 불러오기 전에는 undefined */
  total: number | undefined;
  onSelect: (collectionId: string) => void;
}) {
  return (
    <div className="scrollbar-none flex min-w-0 flex-1 gap-2 overflow-x-auto">
      <Chip variant="solid" className="h-9 px-4 text-[14px]" selected={selectedId === "ALL"} onClick={() => onSelect("ALL")}>
        전체 {total ?? ""}
      </Chip>
      {collections.map((c) => (
        <Chip key={c.id} variant="solid" className="h-9 px-4 text-[14px]" selected={selectedId === c.id} onClick={() => onSelect(c.id)}>
          {c.title} {c.placeCount}
        </Chip>
      ))}
      <Chip variant="solid" className="h-9 px-4 text-[14px]" selected={selectedId === "NONE"} onClick={() => onSelect("NONE")}>
        컬렉션 없음
      </Chip>
    </div>
  );
});
