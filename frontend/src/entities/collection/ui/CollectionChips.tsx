"use client";

import { memo, useEffect, useRef } from "react";
import type { Collection } from "../model";
import { cn } from "@/shared/lib/cn";
import { Chip } from "@/shared/ui/controls";
import { useDragScroll } from "./useDragScroll";

/**
 * 컬렉션 칩 줄: 전체 / 컬렉션마다 하나 / 컬렉션 없음(`showNone`일 때).
 * 내 지도 상단 · 컬렉션 펼침 패널 · 게시물 장소 고르기(#604, 컬렉션 없음 칩은 숨김)에서 씁니다.
 * 전체 칩은 저장한 장소 수, 컬렉션 칩은 서버가 준 컬렉션 장소 수(placeCount, 컬렉션 탭 카드와 같은 값)를 붙입니다 (#572).
 * 컬렉션이 많으면 칩도 많으므로 memo로 감싸, 검색어를 입력할 때마다 다시 그리지 않습니다(#436).
 * 그러려면 `onSelect`는 부모가 useCallback 등으로 고정해서 넘겨야 합니다.
 * 기본은 가로 한 줄(넘치면 가로 스크롤)이고, `wrap`이면 여러 줄로 감습니다(컬렉션 펼침 패널, #576).
 * 한 줄일 때는 고른 칩이 보이도록 스크롤합니다(펼침 패널에서 뒤쪽 컬렉션을 골랐을 때).
 * 한 줄일 때는 마우스로 끌어서 옆으로 움직이고, 놓으면 관성으로 미끄러집니다(#605, useDragScroll).
 */
export const CollectionChips = memo(function CollectionChips({
  collections,
  selectedId,
  total,
  onSelect,
  wrap = false,
  showNone = true,
}: {
  collections: Collection[];
  /** 고른 컬렉션 id. 전체는 "ALL", 컬렉션 없음은 "NONE" */
  selectedId: string;
  /** 저장한 장소 수. 불러오기 전에는 undefined */
  total: number | undefined;
  onSelect: (collectionId: string) => void;
  /** 여러 줄로 감을지 (펼침 패널) */
  wrap?: boolean;
  /** 컬렉션 없음 칩을 보일지 */
  showNone?: boolean;
}) {
  const rootRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (wrap) return;
    rootRef.current?.querySelector('[aria-pressed="true"]')?.scrollIntoView?.({ block: "nearest", inline: "nearest" });
  }, [wrap, selectedId]);
  useDragScroll(rootRef, !wrap);

  return (
    <div
      ref={rootRef}
      className={cn("flex min-w-0 flex-1 gap-2", wrap ? "flex-wrap" : "scrollbar-none overflow-x-auto select-none data-dragging:cursor-grabbing data-dragging:[&_*]:cursor-grabbing")}
    >
      <Chip variant="solid" className="h-9 px-4 text-[14px]" selected={selectedId === "ALL"} onClick={() => onSelect("ALL")}>
        전체 {total ?? ""}
      </Chip>
      {collections.map((c) => (
        <Chip key={c.id} variant="solid" className="h-9 px-4 text-[14px]" selected={selectedId === c.id} onClick={() => onSelect(c.id)}>
          {c.title} {c.placeCount}
        </Chip>
      ))}
      {showNone && (
        <Chip variant="solid" className="h-9 px-4 text-[14px]" selected={selectedId === "NONE"} onClick={() => onSelect("NONE")}>
          컬렉션 없음
        </Chip>
      )}
    </div>
  );
});
