"use client";

import { Check, ChevronDown, ChevronUp } from "lucide-react";
import { useState } from "react";
import {
  ALL_CATEGORIES,
  CATEGORY_LABEL,
  CATEGORY_PIN_ICON,
  DEFAULT_SAVED_PIN_COLORS,
  DEFAULT_SYSTEM_PIN_COLORS,
  SAVED_PIN_COLORS,
  SAVED_PIN_PALETTE,
  SYSTEM_PIN_COLORS,
  SYSTEM_PIN_PALETTE,
  VISIT_STATUS_PIN_LABEL,
  sameSavedPinColors,
  sameSystemPinColors,
  savedPinSwatch,
  systemPinSwatch,
  useSavePinColors,
  type PinColors,
  type PlaceCategory,
  type SavedPinColors,
  type SystemPinColors,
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

/** 팔레트 한 칸 */
interface SwatchOption<K extends string> {
  key: K;
  label: string;
  colorToken: string;
  /** 선택 표시(체크) 색. 없으면 흰색 */
  textColorToken?: string;
}

const SAVED_OPTIONS: SwatchOption<(typeof SAVED_PIN_COLORS)[number]>[] = SAVED_PIN_COLORS.map((key) => ({ key, ...SAVED_PIN_PALETTE[key] }));
const SYSTEM_OPTIONS: SwatchOption<(typeof SYSTEM_PIN_COLORS)[number]>[] = SYSTEM_PIN_COLORS.map((key) => ({ key, ...SYSTEM_PIN_PALETTE[key] }));

/**
 * 지도 핀 색 설정 (아래에서 올라오는 시트).
 * 커스텀: 내가 저장한 장소의 핀 색을 방문 상태별로, 시스템: 기본 제공 장소(SYSTEM)의 카테고리 핀 색을 카테고리별로 고릅니다.
 */
export function PinColorSheet({ open, onClose, current }: { open: boolean; onClose: () => void; current: PinColors }) {
  return (
    <BottomSheet open={open} onClose={onClose} title="핀 색상 설정" description="지도에 보이는 핀 색을 바꿔요.">
      {open && <SheetBody current={current} onClose={onClose} />}
    </BottomSheet>
  );
}

function SheetBody({ current, onClose }: { current: PinColors; onClose: () => void }) {
  const [tab, setTab] = useState<PinColorTab>("custom");
  return (
    <>
      <Tabs items={TABS} value={tab} onChange={setTab} className="mb-3 border-b border-line" />
      {tab === "custom" ? (
        <CustomPinColors current={current.saved} onClose={onClose} />
      ) : (
        <SystemPinColorsEditor current={current.system} onClose={onClose} />
      )}
    </>
  );
}

/* ── 커스텀: 저장 핀 ─────────────────────────────── */

function CustomPinColors({ current, onClose }: { current: SavedPinColors; onClose: () => void }) {
  const [draft, setDraft] = useState<SavedPinColors>(current);
  const { save, pending } = useSaveAndClose(onClose);

  return (
    <>
      <p className="mb-3 text-[12px] text-ink-sub">내가 저장한 장소의 핀 색을 방문 상태별로 골라요.</p>
      <div className="space-y-5">
        {STATUSES.map((status) => (
          <section key={status} aria-labelledby={`pin-color-${status}`}>
            <div className="mb-2 flex items-center gap-2">
              <SavedPinPreview colors={draft} status={status} />
              <h3 id={`pin-color-${status}`} className="text-[15px] font-bold">
                {VISIT_STATUS_PIN_LABEL[status]}
              </h3>
              <span className="text-[12px] text-ink-faint">{SAVED_PIN_PALETTE[draft[status]].label}</span>
            </div>
            <SwatchGrid
              label={`${VISIT_STATUS_PIN_LABEL[status]} 핀 색`}
              options={SAVED_OPTIONS}
              value={draft[status]}
              onChange={(color) => setDraft((prev) => ({ ...prev, [status]: color }))}
            />
          </section>
        ))}
      </div>
      <SheetActions
        pending={pending}
        unchanged={sameSavedPinColors(draft, current)}
        onReset={() => setDraft(DEFAULT_SAVED_PIN_COLORS)}
        onSave={() => save({ saved: draft })}
      />
    </>
  );
}

/** 저장 핀 미리 보기의 예시 아이콘. 실제 핀은 장소 카테고리 아이콘입니다 */
const PreviewIcon = CATEGORY_PIN_ICON.CAFE;

/** 지도에 그려질 저장 핀 모습 미리 보기 (카테고리 아이콘이 든 원. 숫자는 묶음 핀에만 씀) */
function SavedPinPreview({ colors, status }: { colors: SavedPinColors; status: VisitStatus }) {
  const swatch = savedPinSwatch(colors, status);
  return (
    <span
      aria-hidden
      className="inline-flex size-7 shrink-0 items-center justify-center rounded-full border-2 border-white shadow-[0_1px_4px_rgba(0,0,0,0.25)]"
      style={{ backgroundColor: tokenColor(swatch.colorToken), color: tokenColor(swatch.textColorToken) }}
    >
      <PreviewIcon size={14} strokeWidth={2.25} />
    </span>
  );
}

/* ── 시스템: 카테고리 핀 ─────────────────────────── */

function SystemPinColorsEditor({ current, onClose }: { current: SystemPinColors; onClose: () => void }) {
  const [draft, setDraft] = useState<SystemPinColors>(current);
  /** 팔레트를 펼친 카테고리 (한 번에 하나) */
  const [openCategory, setOpenCategory] = useState<PlaceCategory | null>(null);
  const { save, pending } = useSaveAndClose(onClose);

  return (
    <>
      <p className="mb-2 text-[12px] text-ink-sub">기본 제공 장소의 카테고리 핀 색을 골라요. 카테고리를 누르면 색을 고를 수 있어요.</p>
      <ul className="divide-y divide-line">
        {ALL_CATEGORIES.map((category) => {
          const expanded = openCategory === category;
          const panelId = `system-pin-${category}`;
          return (
            <li key={category}>
              <button
                type="button"
                aria-expanded={expanded}
                aria-controls={panelId}
                onClick={() => setOpenCategory(expanded ? null : category)}
                className="flex min-h-12 w-full items-center gap-3 text-left"
              >
                <CategoryPinPreview colors={draft} category={category} />
                <span className="flex-1 text-[15px] font-bold">{CATEGORY_LABEL[category]}</span>
                <span className="text-[12px] text-ink-faint">{systemPinSwatch(draft, category).label}</span>
                {expanded ? (
                  <ChevronUp size={18} className="text-ink-faint" aria-hidden />
                ) : (
                  <ChevronDown size={18} className="text-ink-faint" aria-hidden />
                )}
              </button>
              {expanded && (
                <div id={panelId} className="pb-3">
                  <SwatchGrid
                    label={`${CATEGORY_LABEL[category]} 핀 색`}
                    options={SYSTEM_OPTIONS}
                    value={draft[category]}
                    onChange={(color) => setDraft((prev) => ({ ...prev, [category]: color }))}
                  />
                </div>
              )}
            </li>
          );
        })}
      </ul>
      <SheetActions
        pending={pending}
        unchanged={sameSystemPinColors(draft, current)}
        onReset={() => setDraft(DEFAULT_SYSTEM_PIN_COLORS)}
        onSave={() => save({ system: draft })}
      />
    </>
  );
}

/** 지도에 그려질 카테고리 핀 모습 미리 보기 (색 원 + 흰 아이콘) */
function CategoryPinPreview({ colors, category }: { colors: SystemPinColors; category: PlaceCategory }) {
  const Icon = CATEGORY_PIN_ICON[category];
  return (
    <span
      aria-hidden
      className="inline-flex size-7 shrink-0 items-center justify-center rounded-full border-2 border-white text-white shadow-[0_1px_3px_rgba(0,0,0,0.3)]"
      style={{ backgroundColor: tokenColor(systemPinSwatch(colors, category).colorToken) }}
    >
      <Icon size={14} strokeWidth={2.25} />
    </span>
  );
}

/* ── 공통 ─────────────────────────────────────── */

/** 저장하고 닫기. 실패하면 안내만 하고 시트는 그대로 둡니다. */
function useSaveAndClose(onClose: () => void) {
  const mutation = useSavePinColors();
  const toast = useToast();
  const save = (input: Partial<PinColors>) =>
    mutation.mutate(input, {
      onSuccess: onClose,
      onError: (err) => toast({ message: errorMessage(err) }),
    });
  return { save, pending: mutation.isPending };
}

function SheetActions({ pending, unchanged, onReset, onSave }: { pending: boolean; unchanged: boolean; onReset: () => void; onSave: () => void }) {
  return (
    <div className="mt-5 grid grid-cols-[auto_1fr] gap-2 pb-[calc(8px+env(safe-area-inset-bottom))]">
      <Button variant="ghost" size="md" onClick={onReset} disabled={pending}>
        기본값으로
      </Button>
      <Button size="md" onClick={onSave} disabled={pending || unchanged}>
        {pending ? "저장 중…" : "저장"}
      </Button>
    </div>
  );
}

/** 팔레트 색 고르기 (라디오 그룹) */
function SwatchGrid<K extends string>({
  label,
  options,
  value,
  onChange,
}: {
  label: string;
  options: SwatchOption<K>[];
  value: K;
  onChange: (key: K) => void;
}) {
  return (
    <div role="radiogroup" aria-label={label} className="flex flex-wrap gap-2.5">
      {options.map((option) => {
        const selected = option.key === value;
        return (
          <button
            key={option.key}
            type="button"
            role="radio"
            aria-checked={selected}
            aria-label={option.label}
            onClick={() => onChange(option.key)}
            className={cn(
              "inline-flex size-9 items-center justify-center rounded-full border border-line shadow-sm",
              !option.textColorToken && "text-white",
              selected && "ring-2 ring-primary-deep ring-offset-2",
            )}
            style={{
              backgroundColor: tokenColor(option.colorToken),
              ...(option.textColorToken && { color: tokenColor(option.textColorToken) }),
            }}
          >
            {selected && <Check size={16} strokeWidth={3} aria-hidden />}
          </button>
        );
      })}
    </div>
  );
}
