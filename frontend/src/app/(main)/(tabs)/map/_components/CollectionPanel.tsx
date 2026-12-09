"use client";

import { X } from "lucide-react";
import { useCallback, useEffect, useId, useRef } from "react";
import type { Collection } from "@/entities/collection";
import { CollectionChips } from "./CollectionChips";

/**
 * 컬렉션 펼침 패널 (#576): 상단 헤더 바로 아래로 화면 절반만큼 내려와 내 컬렉션을 모두 보여 줍니다. 넘치면 패널 안에서 스크롤합니다.
 * 헤더(sticky) 안에 absolute로 두므로 헤더 아래 지도 · 목록 위에 겹칩니다. 칩을 고르면 그 컬렉션으로 거르고 닫습니다.
 * 바깥(어두운 배경 · 헤더)을 누르거나 Esc를 누르면 닫히고, 닫히면 열기 전 포커스(보기 메뉴 버튼)로 돌아갑니다.
 * 모달이므로 열려 있는 동안 Tab · Shift+Tab은 패널 안에서만 돕니다(헤더 · 탭바로 빠져나가지 않음).
 */
export function CollectionPanel({
  open,
  onClose,
  collections,
  selectedId,
  total,
  onSelect,
}: {
  open: boolean;
  onClose: () => void;
  collections: Collection[];
  selectedId: string;
  total: number | undefined;
  onSelect: (collectionId: string) => void;
}) {
  const panelRef = useRef<HTMLDivElement>(null);
  const titleId = useId();
  const onCloseRef = useRef(onClose);
  useEffect(() => {
    onCloseRef.current = onClose;
  });

  useEffect(() => {
    if (!open) return;
    const previousFocus = document.activeElement as HTMLElement | null;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    // 고른 칩에 포커스를 두어, 키보드로도 바로 다른 컬렉션으로 옮겨 갈 수 있게 합니다
    const selected = panelRef.current?.querySelector<HTMLElement>('[aria-pressed="true"]');
    (selected ?? panelRef.current)?.focus({ preventScroll: true });
    selected?.scrollIntoView?.({ block: "nearest" });

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onCloseRef.current();
      else if (e.key === "Tab" && panelRef.current) trapTab(e, panelRef.current);
    };
    const onPointerDown = (e: PointerEvent) => {
      if (!panelRef.current?.contains(e.target as Node)) onCloseRef.current();
    };
    window.addEventListener("keydown", onKeyDown);
    document.addEventListener("pointerdown", onPointerDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      document.removeEventListener("pointerdown", onPointerDown);
      document.body.style.overflow = previousOverflow;
      previousFocus?.focus?.({ preventScroll: true });
    };
  }, [open]);

  // CollectionChips는 memo라 onSelect를 고정합니다
  const pick = useCallback(
    (collectionId: string) => {
      onSelect(collectionId);
      onCloseRef.current();
    },
    [onSelect],
  );

  if (!open) return null;

  return (
    <>
      <div className="absolute inset-x-0 top-full h-dvh bg-black/40 motion-safe:animate-fade-in" aria-hidden />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        className="absolute inset-x-0 top-full flex max-h-[50dvh] flex-col rounded-b-[20px] bg-bg shadow-[0_8px_20px_rgba(0,0,0,0.15)] outline-none motion-safe:animate-panel-down"
      >
        <div className="flex shrink-0 items-center justify-between px-5 pt-1 pb-2">
          <h2 id={titleId} className="text-[15px] font-bold">
            내 컬렉션 <span className="text-ink-sub tabular-nums">{collections.length}</span>
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="컬렉션 접기"
            className="-mr-2 inline-flex size-9 items-center justify-center rounded-full text-ink-sub active:bg-fill"
          >
            <X size={18} />
          </button>
        </div>
        <div className="min-h-0 overflow-y-auto overscroll-contain px-5 pb-5">
          <CollectionChips collections={collections} selectedId={selectedId} total={total} onSelect={pick} wrap />
        </div>
      </div>
    </>
  );
}

const FOCUSABLE = 'button:not([disabled]), [href], input:not([disabled]), [tabindex]:not([tabindex="-1"])';

/** Tab이 패널 끝에 닿으면 반대쪽 끝으로 돌리고, 포커스가 패널 밖에 있으면 안으로 데려옵니다 */
function trapTab(e: KeyboardEvent, panel: HTMLElement) {
  const items = Array.from(panel.querySelectorAll<HTMLElement>(FOCUSABLE));
  if (items.length === 0) {
    e.preventDefault();
    panel.focus();
    return;
  }
  const first = items[0];
  const last = items[items.length - 1];
  const active = document.activeElement;
  const inside = active instanceof Node && panel.contains(active);
  if (e.shiftKey ? !inside || active === first || active === panel : !inside || active === last) {
    e.preventDefault();
    (e.shiftKey ? last : first).focus();
  }
}
