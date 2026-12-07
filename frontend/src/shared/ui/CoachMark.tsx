"use client";

import { useEffect, useState } from "react";
import { createPortal } from "react-dom";

type Box = { top: number; left: number; width: number; height: number };

function sameBox(a: Box | null, b: Box | null) {
  if (a === b) return true;
  if (!a || !b) return false;
  return Math.abs(a.top - b.top) < 1
    && Math.abs(a.left - b.left) < 1
    && Math.abs(a.width - b.width) < 1
    && Math.abs(a.height - b.height) < 1;
}

function useTargetBox(selector: string | null) {
  const [box, setBox] = useState<Box | null>(null);

  useEffect(() => {
    if (!selector) return;
    let alive = true;
    let frame = 0;
    const measure = () => {
      if (!alive) return;
      const el = document.querySelector(selector);
      const rect = el?.getBoundingClientRect();
      const next = rect && rect.width > 0
        ? {
            top: Math.round(rect.top),
            left: Math.round(rect.left),
            width: Math.round(rect.width),
            height: Math.round(rect.height),
          }
        : null;
      setBox((prev) => (sameBox(prev, next) ? prev : next));
      frame = requestAnimationFrame(measure);
    };
    frame = requestAnimationFrame(measure);
    return () => {
      alive = false;
      cancelAnimationFrame(frame);
    };
  }, [selector]);

  return box;
}

/** 첫 줄은 단계 이름, "다음:" 줄은 이어질 일, 나머지는 설명 */
function splitCopy(copy: string) {
  const lines = copy.split("\n").map((line) => line.trim()).filter(Boolean);
  const title = lines[0] ?? "";
  const nextLine = lines.find((line) => line.startsWith("다음:"));
  const body = lines.filter((line) => line !== title && line !== nextLine).join(" ");
  return { title: title.replace(/^\d+\.\s*/, ""), body, next: nextLine?.replace(/^다음:\s*/, "") };
}

/** 화면을 어둡게 하고 한 자리만 눌러 지나갈 수 있게 비춤 */
export function CoachMark({
  label,
  copy,
  selector,
  round = false,
  passThrough = true,
  actions,
}: {
  label: string;
  copy: string;
  selector: string;
  round?: boolean;
  /** 비춘 자리를 누를 수 있음. 끄면 안내의 다음으로만 넘어감 */
  passThrough?: boolean;
  actions: { label: string; onClick: () => void }[];
}) {
  const box = useTargetBox(selector);
  const parts = splitCopy(copy);

  useEffect(() => {
    const el = document.querySelector(selector);
    const rect = el?.getBoundingClientRect();
    if (!rect) return;
    const inView = rect.top >= 8 && rect.bottom <= window.innerHeight - 8;
    if (!inView) el?.scrollIntoView({ block: "nearest" });
  }, [selector]);

  useEffect(() => {
    const previous = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.body.style.overflow = previous;
    };
  }, []);

  if (typeof document === "undefined") return null;

  const pad = round ? 10 : 8;
  const hole = box
    ? { top: box.top - pad, left: box.left - pad, width: box.width + pad * 2, height: box.height + pad * 2 }
    : null;
  const tipWidth = Math.min(320, window.innerWidth - 32);
  const tipLeft = hole
    ? Math.min(Math.max(16, hole.left + hole.width / 2 - tipWidth / 2), window.innerWidth - tipWidth - 16)
    : 16;
  const tipBelow = hole !== null && hole.top + hole.height / 2 < window.innerHeight / 2;
  const tipStyle = hole && tipBelow
    ? { left: tipLeft, top: hole.top + hole.height + 14, width: tipWidth }
    : { left: tipLeft, bottom: hole ? window.innerHeight - hole.top + 14 : 96, width: tipWidth };

  return createPortal(
    <div className="pointer-events-none fixed inset-0 z-[100]" role="dialog" aria-modal="true" aria-label={label}>
      {hole ? (
        <div
          aria-hidden
          className="pointer-events-none absolute"
          style={{
            top: hole.top,
            left: hole.left,
            width: hole.width,
            height: hole.height,
            borderRadius: round ? 9999 : 18,
            boxShadow: "0 0 0 2px var(--color-primary), 0 0 0 7px color-mix(in srgb, var(--color-primary) 45%, transparent), 0 0 0 9999px rgb(0 0 0 / 0.55)",
          }}
        />
      ) : (
        <div className="pointer-events-auto absolute inset-0 bg-black/55" />
      )}
      {hole ? <Blockers hole={hole} coverHole={!passThrough} /> : null}
      <div className="pointer-events-auto absolute" style={tipStyle}>
        <div className="relative">
          <div className="overflow-hidden rounded-[20px] border border-line bg-bg shadow-lg">
            <div className="h-1.5 bg-primary" />
            <div className="px-4 pt-3 pb-3.5">
            <p className="text-[16px] leading-snug font-bold text-ink">{parts.title}</p>
            {parts.body ? <p className="mt-1.5 text-[13px] leading-relaxed text-ink-sub">{parts.body}</p> : null}
            {parts.next ? (
              <p className="mt-3 rounded-xl bg-soft px-3 py-2 text-[12px] leading-relaxed text-ink">
                <span className="font-bold text-primary-deep">다음 </span>
                {parts.next}
              </p>
            ) : null}
            <div className="mt-3 flex items-center justify-between gap-3">
              {actions.map((action) =>
                action.label === "건너뛰기" ? (
                  <button key={action.label} type="button" onClick={action.onClick} className="h-9 px-1 text-[13px] font-bold text-ink-faint">
                    {action.label}
                  </button>
                ) : (
                  <button
                    key={action.label}
                    type="button"
                    onClick={action.onClick}
                    className="ml-auto h-9 rounded-full bg-primary px-4 text-[13px] font-bold text-on-primary"
                  >
                    {action.label}
                  </button>
                ),
              )}
            </div>
          </div>
          </div>
          <span
            aria-hidden
            className={tipBelow
              ? "absolute left-1/2 -top-1.5 size-3 -translate-x-1/2 rotate-45 border-t border-l border-line bg-primary"
              : "absolute left-1/2 -bottom-1.5 size-3 -translate-x-1/2 rotate-45 border-r border-b border-line bg-bg"}
          />
        </div>
      </div>
    </div>,
    document.body,
  );
}

function Blockers({ hole, coverHole }: { hole: Box; coverHole: boolean }) {
  const bottom = hole.top + hole.height;
  const right = hole.left + hole.width;
  return (
    <>
      {coverHole ? (
        <div
          className="pointer-events-auto absolute"
          style={{ top: hole.top, left: hole.left, width: hole.width, height: hole.height }}
        />
      ) : null}
      <div className="pointer-events-auto absolute inset-x-0 top-0" style={{ height: Math.max(0, hole.top) }} />
      <div className="pointer-events-auto absolute inset-x-0" style={{ top: bottom, bottom: 0 }} />
      <div className="pointer-events-auto absolute" style={{ top: hole.top, left: 0, width: Math.max(0, hole.left), height: hole.height }} />
      <div className="pointer-events-auto absolute" style={{ top: hole.top, left: right, right: 0, height: hole.height }} />
    </>
  );
}
