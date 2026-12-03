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
import { Clock3, GripVertical } from "lucide-react";
import type { PlanItem } from "@/entities/plan";
import { cn } from "@/shared/lib/cn";

/**
 * 동선 추천 시트의 작은 순서 목록: 핸들을 끌어 옮기면 지도 경로선과 이동 시간이 바로 바뀝니다(#395).
 * 일정 화면의 PlanList보다 작게 그려 지도에 자리를 내줍니다.
 */
export function RouteDraftList({ items, onMove }: { items: PlanItem[]; onMove: (from: number, to: number) => void }) {
  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 6 } }),
    useSensor(TouchSensor, { activationConstraint: { delay: 150, tolerance: 6 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  );

  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (!over || active.id === over.id) return;
    onMove(
      items.findIndex((i) => i.id === active.id),
      items.findIndex((i) => i.id === over.id),
    );
  };

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={closestCenter}
      onDragEnd={onDragEnd}
      accessibility={{ screenReaderInstructions: { draggable: "스페이스로 들어 올리고 화살표로 옮긴 뒤 스페이스로 놓아요." } }}
    >
      <SortableContext items={items.map((i) => i.id)} strategy={verticalListSortingStrategy}>
        <ol className="flex flex-col gap-1">
          {items.map((item, index) => (
            <Row key={item.id} item={item} order={index + 1} />
          ))}
        </ol>
      </SortableContext>
    </DndContext>
  );
}

function Row({ item, order }: { item: PlanItem; order: number }) {
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id: item.id });

  return (
    <li
      ref={setNodeRef}
      style={{ transform: CSS.Translate.toString(transform), transition }}
      className={cn(
        "relative flex items-center gap-2 rounded-lg border bg-bg pl-2.5",
        isDragging ? "z-10 border-primary shadow-lg" : "border-line",
      )}
    >
      <span className="flex size-5 shrink-0 items-center justify-center rounded-full bg-primary text-[10px] font-bold text-on-primary">
        {order}
      </span>
      <span className="min-w-0 flex-1 truncate py-1.5 text-[12px] font-bold">{item.place.name}</span>
      {item.fixedTime && (
        <span className="inline-flex shrink-0 items-center gap-0.5 text-[11px] font-bold text-primary-deep tabular-nums">
          <Clock3 size={11} /> {item.fixedTime}
        </span>
      )}
      <button
        type="button"
        ref={setActivatorNodeRef}
        {...attributes}
        {...listeners}
        aria-label={`${item.place.name} 순서 옮기기`}
        className="flex size-9 shrink-0 cursor-grab touch-none items-center justify-center text-ink-faint active:cursor-grabbing active:bg-fill"
      >
        <GripVertical size={16} />
      </button>
    </li>
  );
}
