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
import { GripVertical } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "@/shared/lib/cn";

interface SortablePlaceListProps<T extends { id: string; name: string }> {
  places: T[];
  /** 한 장소를 다른 장소 자리로 옮김 (저장은 화면이 '위치 변경 완료'에서) */
  onMove: (activeId: string, overId: string) => void;
  /** 장소 한 줄 (핸들 왼쪽에 그림) */
  renderItem: (place: T) => ReactNode;
}

/**
 * 컬렉션 상세에서 소유자가 핸들을 끌어 장소 순서를 바꾸는 목록 (#146).
 * 드래그는 일정 화면(PlanList)과 같은 @dnd-kit/sortable 설정입니다(손가락은 꾹 눌러서, 키보드는 스페이스 · 화살표).
 */
export function SortablePlaceList<T extends { id: string; name: string }>({ places, onMove, renderItem }: SortablePlaceListProps<T>) {
  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 6 } }),
    useSensor(TouchSensor, { activationConstraint: { delay: 150, tolerance: 6 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  );

  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (!over || active.id === over.id) return;
    onMove(String(active.id), String(over.id));
  };

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={closestCenter}
      onDragEnd={onDragEnd}
      accessibility={{ screenReaderInstructions: { draggable: "스페이스로 들어 올리고 화살표로 옮긴 뒤 스페이스로 놓아요." } }}
    >
      <SortableContext items={places.map((p) => p.id)} strategy={verticalListSortingStrategy}>
        <ul className="mt-3 divide-y divide-line">
          {places.map((place) => (
            <SortableRow key={place.id} id={place.id} name={place.name}>
              {renderItem(place)}
            </SortableRow>
          ))}
        </ul>
      </SortableContext>
    </DndContext>
  );
}

function SortableRow({ id, name, children }: { id: string; name: string; children: ReactNode }) {
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id });
  return (
    <li
      ref={setNodeRef}
      style={{ transform: CSS.Translate.toString(transform), transition }}
      className={cn("relative flex items-center gap-1 bg-bg", isDragging && "z-10 rounded-card shadow-lg")}
    >
      <div className="min-w-0 flex-1">{children}</div>
      <button
        type="button"
        ref={setActivatorNodeRef}
        {...attributes}
        {...listeners}
        aria-label={`${name} 순서 옮기기`}
        className="flex size-11 shrink-0 cursor-grab touch-none items-center justify-center text-ink-faint active:cursor-grabbing active:bg-fill"
      >
        <GripVertical size={20} />
      </button>
    </li>
  );
}
