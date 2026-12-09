"use client";

import { FolderOpen, List, Map as MapIcon, Plus } from "lucide-react";
import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import { cn } from "@/shared/lib/cn";

/**
 * 내 지도 컬렉션 줄 오른쪽의 스피드 다이얼 (#576).
 * 누르면 아래로 [목록으로 보기 / 지도로 보기]와 [컬렉션 펼치기]가 펼쳐집니다. 보기 전환은 지금 보기의 반대쪽만 보여 줍니다.
 * 하나를 고르거나, 바깥을 누르거나, Esc를 누르면 닫힙니다.
 * 항목이 둘뿐이라 ARIA 메뉴(방향키 탐색)가 아니라 펼침 버튼 + 일반 버튼 묶음입니다. 다이얼 버튼 다음 Tab으로 항목에 갑니다.
 */
export function ViewSpeedDial({
  view,
  onToggleView,
  onOpenCollections,
}: {
  view: "map" | "list";
  onToggleView: () => void;
  onOpenCollections: () => void;
}) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const menuId = useId();

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (e: PointerEvent) => {
      if (!rootRef.current?.contains(e.target as Node)) setOpen(false);
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      setOpen(false);
      triggerRef.current?.focus();
    };
    document.addEventListener("pointerdown", onPointerDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [open]);

  // 항목은 닫히면서 사라지므로 포커스를 다이얼 버튼으로 먼저 돌려 둡니다(펼침 패널이 닫힐 때 여기로 돌아옴)
  const pick = (action: () => void) => {
    setOpen(false);
    triggerRef.current?.focus();
    action();
  };

  return (
    <div ref={rootRef} className="relative shrink-0">
      <button
        ref={triggerRef}
        type="button"
        aria-label={open ? "보기 메뉴 닫기" : "보기 메뉴 열기"}
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        onClick={() => setOpen((v) => !v)}
        className={cn(
          "inline-flex size-9 items-center justify-center rounded-full active:brightness-95",
          open ? "bg-primary-deep text-white" : "bg-accent-soft text-primary-deep",
        )}
      >
        <Plus size={18} className={cn("motion-safe:transition-transform", open && "rotate-45")} aria-hidden />
      </button>
      {open && (
        <div id={menuId} role="group" aria-label="보기 메뉴" className="absolute top-full right-0 z-40 mt-2 flex flex-col items-end gap-2">
          <DialItem
            label={view === "map" ? "목록으로 보기" : "지도로 보기"}
            icon={view === "map" ? <List size={17} /> : <MapIcon size={17} />}
            onSelect={() => pick(onToggleView)}
          />
          <DialItem label="컬렉션 펼치기" icon={<FolderOpen size={17} />} onSelect={() => pick(onOpenCollections)} />
        </div>
      )}
    </div>
  );
}

/** 다이얼 항목: 이름표 + 둥근 아이콘. 이름표까지 눌러도 됩니다 */
function DialItem({ label, icon, onSelect }: { label: string; icon: ReactNode; onSelect: () => void }) {
  return (
    <button
      type="button"
      onClick={onSelect}
      className="flex items-center gap-2 motion-safe:animate-fade-in"
    >
      <span className="rounded-full bg-bg px-3 py-1.5 text-[13px] font-bold whitespace-nowrap text-ink shadow-[0_2px_8px_rgba(0,0,0,0.15)]">
        {label}
      </span>
      <span className="inline-flex size-9 items-center justify-center rounded-full bg-bg text-primary-deep shadow-[0_2px_8px_rgba(0,0,0,0.15)]" aria-hidden>
        {icon}
      </span>
    </button>
  );
}
