"use client";

import { Check } from "lucide-react";
import { useState } from "react";
import {
  DEFAULT_SAVED_PIN_COLORS,
  SAVED_PIN_COLORS,
  SAVED_PIN_PALETTE,
  VISIT_STATUS_PIN_LABEL,
  sameSavedPinColors,
  savedPinSwatch,
  useSaveSavedPinColors,
  type SavedPinColor,
  type SavedPinColors,
  type VisitStatus,
} from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { useToast } from "@/shared/ui/Toast";

type PinColorTab = "custom" | "system";

const TABS: { value: PinColorTab; label: string }[] = [
  { value: "custom", label: "커스텀" },
  { value: "system", label: "시스템" },
];

const STATUSES: VisitStatus[] = ["WANT_TO_GO", "VISITED"];

/** 토큰 이름을 CSS 값으로 (색 값은 globals.css에만 있습니다) */
const tokenColor = (token: string) => `var(${token})`;

/**
 * 지도 핀 색 설정 (아래에서 올라오는 시트).
 * 커스텀: 내가 저장한 장소의 핀 색을 방문 상태별로 고릅니다. 시스템: 기본 제공 카테고리 핀 색 (준비 중)
 */
export function PinColorSheet({ open, onClose, current }: { open: boolean; onClose: () => void; current: SavedPinColors }) {
  return (
    <BottomSheet open={open} onClose={onClose} title="핀 색상 설정" description="지도에 보이는 핀 색을 바꿔요.">
      {open && <SheetBody current={current} onClose={onClose} />}
    </BottomSheet>
  );
}

function SheetBody({ current, onClose }: { current: SavedPinColors; onClose: () => void }) {
  const [tab, setTab] = useState<PinColorTab>("custom");
  return (
    <>
      <Tabs items={TABS} value={tab} onChange={setTab} className="mb-3 border-b border-line" />
      {tab === "custom" ? (
        <CustomPinColors current={current} onClose={onClose} />
      ) : (
        <p className="py-8 text-center text-[13px] text-ink-faint">기본 제공 핀 색상 설정은 준비 중이에요.</p>
      )}
    </>
  );
}

function CustomPinColors({ current, onClose }: { current: SavedPinColors; onClose: () => void }) {
  const [draft, setDraft] = useState<SavedPinColors>(current);
  const save = useSaveSavedPinColors();
  const toast = useToast();
  const unchanged = sameSavedPinColors(draft, current);

  const submit = () =>
    save.mutate(draft, {
      onSuccess: onClose,
      onError: (err) => toast({ message: errorMessage(err) }),
    });

  return (
    <>
      <p className="mb-3 text-[12px] text-ink-sub">내가 저장한 장소의 핀 색을 방문 상태별로 골라요.</p>
      <div className="space-y-5">
        {STATUSES.map((status) => (
          <section key={status} aria-labelledby={`pin-color-${status}`}>
            <div className="mb-2 flex items-center gap-2">
              <PinPreview colors={draft} status={status} />
              <h3 id={`pin-color-${status}`} className="text-[15px] font-bold">
                {VISIT_STATUS_PIN_LABEL[status]}
              </h3>
              <span className="text-[12px] text-ink-faint">{SAVED_PIN_PALETTE[draft[status]].label}</span>
            </div>
            <SwatchGrid
              label={`${VISIT_STATUS_PIN_LABEL[status]} 핀 색`}
              value={draft[status]}
              onChange={(color) => setDraft((prev) => ({ ...prev, [status]: color }))}
            />
          </section>
        ))}
      </div>
      <div className="mt-5 grid grid-cols-[auto_1fr] gap-2 pb-[calc(8px+env(safe-area-inset-bottom))]">
        <Button variant="ghost" size="md" onClick={() => setDraft(DEFAULT_SAVED_PIN_COLORS)} disabled={save.isPending}>
          기본값으로
        </Button>
        <Button size="md" onClick={submit} disabled={save.isPending || unchanged}>
          {save.isPending ? "저장 중…" : "저장"}
        </Button>
      </div>
    </>
  );
}

/** 지도에 그려질 저장 핀 모습 미리 보기 (번호가 있는 원) */
function PinPreview({ colors, status }: { colors: SavedPinColors; status: VisitStatus }) {
  const swatch = savedPinSwatch(colors, status);
  return (
    <span
      aria-hidden
      className="inline-flex size-7 items-center justify-center rounded-full border-2 border-white text-[12px] font-bold shadow-[0_1px_4px_rgba(0,0,0,0.25)]"
      style={{ backgroundColor: tokenColor(swatch.colorToken), color: tokenColor(swatch.textColorToken) }}
    >
      1
    </span>
  );
}

/** 팔레트 색 고르기 (라디오 그룹) */
function SwatchGrid({ label, value, onChange }: { label: string; value: SavedPinColor; onChange: (c: SavedPinColor) => void }) {
  return (
    <div role="radiogroup" aria-label={label} className="flex flex-wrap gap-2.5">
      {SAVED_PIN_COLORS.map((color) => {
        const swatch = SAVED_PIN_PALETTE[color];
        const selected = color === value;
        return (
          <button
            key={color}
            type="button"
            role="radio"
            aria-checked={selected}
            aria-label={swatch.label}
            onClick={() => onChange(color)}
            className={cn(
              "inline-flex size-9 items-center justify-center rounded-full border border-line shadow-sm",
              selected && "ring-2 ring-primary-deep ring-offset-2",
            )}
            style={{ backgroundColor: tokenColor(swatch.colorToken), color: tokenColor(swatch.textColorToken) }}
          >
            {selected && <Check size={16} strokeWidth={3} aria-hidden />}
          </button>
        );
      })}
    </div>
  );
}
