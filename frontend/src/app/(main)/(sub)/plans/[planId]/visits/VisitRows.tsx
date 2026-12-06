"use client";

import {
  closestCenter,
  DndContext,
  KeyboardSensor,
  PointerSensor,
  TouchSensor,
  useSensor,
  useSensors,
  type DragEndEvent,
} from "@dnd-kit/core";
import { SortableContext, sortableKeyboardCoordinates, useSortable, verticalListSortingStrategy } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { GripVertical, X } from "lucide-react";
import { categoryLabel } from "@/entities/place";
import { cn } from "@/shared/lib/cn";
import { CheckMark } from "@/shared/ui/controls";
import type { VisitRow } from "./_lib/visitRecord";

interface VisitRowsProps {
  rows: VisitRow[];
  onMove: (from: number, to: number) => void;
  onToggle: (key: string) => void;
  onRemove: (row: VisitRow) => void;
}

/**
 * 방문 기록 목록: 핸들을 끌어 실제로 다닌 순서로 옮기고, 눌러서 다녀온 곳을 체크하고, ✕로 일정에서 뺍니다.
 * 일정에 없었지만 들른 곳은 ‘추가’로 표시하고 언제나 다녀온 곳입니다.
 */
export function VisitRows({ rows, onMove, onToggle, onRemove }: VisitRowsProps) {
  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 6 } }),
    useSensor(TouchSensor, { activationConstraint: { delay: 150, tolerance: 6 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  );

  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (!over || active.id === over.id) return;
    onMove(
      rows.findIndex((r) => r.key === active.id),
      rows.findIndex((r) => r.key === over.id),
    );
  };

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={closestCenter}
      onDragEnd={onDragEnd}
      accessibility={{ screenReaderInstructions: { draggable: "스페이스로 들어 올리고 화살표로 옮긴 뒤 스페이스로 놓아요." } }}
    >
      <SortableContext items={rows.map((r) => r.key)} strategy={verticalListSortingStrategy}>
        <ol className="space-y-2">
          {rows.map((row, index) => (
            <Row key={row.key} row={row} order={index + 1} onToggle={() => onToggle(row.key)} onRemove={() => onRemove(row)} />
          ))}
        </ol>
      </SortableContext>
    </DndContext>
  );
}

function Row({ row, order, onToggle, onRemove }: { row: VisitRow; order: number; onToggle: () => void; onRemove: () => void }) {
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id: row.key });
  const extra = row.itemId === null;
  const meta = [categoryLabel(row.place.category), row.place.region, row.fixedTime].filter(Boolean).join(" · ");

  return (
    <li
      ref={setNodeRef}
      style={{ transform: CSS.Translate.toString(transform), transition }}
      className={cn(
        "relative flex items-center rounded-card border bg-bg",
        isDragging ? "z-10 border-primary shadow-lg" : row.visited ? "border-line bg-soft" : "border-line",
      )}
    >
      <button
        type="button"
        role="checkbox"
        aria-checked={row.visited}
        aria-disabled={extra}
        onClick={onToggle}
        className="flex min-w-0 flex-1 items-center gap-3 py-3 pl-3 text-left"
      >
        <span className="w-4 shrink-0 text-center text-[12px] font-bold text-ink-faint tabular-nums">{order}</span>
        <CheckMark checked={row.visited} round />
        <span className="min-w-0 flex-1">
          <span className="flex items-center gap-1.5">
            <span className="truncate text-[14px] font-bold">{row.place.name}</span>
            {extra && <span className="shrink-0 rounded bg-selected px-1.5 py-0.5 text-[11px] font-bold text-primary-deep">추가</span>}
          </span>
          {meta && <span className="block truncate text-[12px] text-ink-sub">{meta}</span>}
        </span>
      </button>
      <button
        type="button"
        onClick={onRemove}
        aria-label={`${row.place.name} 일정에서 빼기`}
        className="inline-flex size-10 shrink-0 items-center justify-center text-ink-faint active:bg-fill"
      >
        <X size={16} />
      </button>
      <button
        type="button"
        ref={setActivatorNodeRef}
        {...attributes}
        {...listeners}
        aria-label={`${row.place.name} 순서 옮기기`}
        className="flex size-11 shrink-0 cursor-grab touch-none items-center justify-center text-ink-faint active:cursor-grabbing active:bg-fill"
      >
        <GripVertical size={20} />
      </button>
    </li>
  );
}
