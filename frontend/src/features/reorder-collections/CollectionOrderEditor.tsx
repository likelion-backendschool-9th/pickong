"use client";

import { ArrowUpDown } from "lucide-react";
import { useState, type ReactNode } from "react";
import { CollectionCard, useReorderCollections, type Collection } from "@/entities/collection";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { applyOrder, isSameOrder, moveId } from "@/shared/lib/order";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { SortableList } from "@/shared/ui/SortableList";
import { useToast } from "@/shared/ui/Toast";

interface CollectionOrderEditorProps {
  /** 화면에 보이는 내 컬렉션 (서버 순서) */
  collections: Collection[];
  /** 목록 위 왼쪽 제목 줄 (예: "내 컬렉션 3"). 오른쪽에 순서 변경 버튼이 붙음 */
  title?: ReactNode;
  /**
   * 보이는 컬렉션의 새 순서(id)로 저장할 전체 순서를 만듭니다. 기본은 그대로 보냄.
   * 프로필처럼 일부만 보일 때 숨겨진 컬렉션을 제자리에 두는 데 씁니다.
   */
  toSave?: (visibleIds: string[]) => string[];
  /** 순서 변경을 시작 · 끝낼 때 (프로필은 그동안 공개 범위 필터를 막음) */
  onEditingChange?: (editing: boolean) => void;
}

/**
 * 내 컬렉션 목록 + 순서 변경 (#585). "순서 변경" → 핸들을 끌어 옮김 → "완료"로 저장(PUT /collections/reorder).
 * 컬렉션 상세의 장소 위치 변경과 같은 방식이며, 저장 전 순서는 화면에만 있습니다. 바꾸지 않고 "완료"면 요청하지 않습니다.
 */
export function CollectionOrderEditor({ collections, title, toSave = (ids) => ids, onEditingChange }: CollectionOrderEditorProps) {
  const [editing, setEditing] = useState(false);
  /** 끌어서 바꾼 순서(컬렉션 id). null이면 서버 순서 */
  const [order, setOrder] = useState<string[] | null>(null);
  const reorder = useReorderCollections();
  const toast = useToast();

  const shown = editing ? applyOrder(collections, order) : collections;
  const canReorder = collections.length > 1;
  /** 제목도 순서 변경 버튼도 없으면 빈 줄이 생기므로 그리지 않음 (컬렉션 탭에 1개뿐일 때, #593 리뷰) */
  const showHeader = editing || !!title || canReorder;
  const setMode = (next: boolean) => {
    setEditing(next);
    setOrder(null);
    reorder.reset();
    onEditingChange?.(next);
  };
  const move = (activeId: string, overId: string) => setOrder(moveId(shown.map((c) => c.id), activeId, overId));
  const finish = () => {
    if (isSameOrder(collections, order)) {
      setMode(false);
      return;
    }
    reorder.mutate(toSave(shown.map((c) => c.id)), {
      onSuccess: () => {
        setMode(false);
        toast({ message: "컬렉션 순서를 바꿨어요" });
      },
    });
  };

  return (
    <div>
      {showHeader && (
        <div className="flex min-h-11 items-center justify-between gap-2 pt-2">
          <div className="min-w-0 text-[13px] font-bold">{title}</div>
          {editing ? (
            <div className="flex shrink-0 gap-1.5">
              <Button variant="outline" size="sm" onClick={() => setMode(false)} disabled={reorder.isPending}>
                취소
              </Button>
              <Button size="sm" onClick={finish} loading={reorder.isPending}>
                완료
              </Button>
            </div>
          ) : (
            canReorder && (
              <Button variant="ghost" size="sm" onClick={() => setMode(true)} icon={<ArrowUpDown size={15} />}>
                순서 변경
              </Button>
            )
          )}
        </div>
      )}
      {editing ? (
        <>
          <p className="text-[12px] text-ink-faint">오른쪽 손잡이를 끌어 순서를 바꾼 뒤 완료를 눌러요.</p>
          <SortableList
            items={shown}
            onMove={move}
            itemLabel={(c) => c.title}
            renderItem={(c) => <CollectionCard collection={c} href={null} />}
          />
          {reorder.isError && <Notice tone="danger" className="mt-3">{errorMessage(reorder.error)}</Notice>}
        </>
      ) : (
        <div className={cn("divide-y divide-line", !showHeader && "mt-2")}>
          {collections.map((c) => (
            <CollectionCard key={c.id} collection={c} />
          ))}
        </div>
      )}
    </div>
  );
}
