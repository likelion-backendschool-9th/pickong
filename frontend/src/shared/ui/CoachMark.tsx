"use client";

import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { layoutCallouts, type Rect } from "./coachMarkLayout";

type Box = Rect;

function sameBox(a: Box | null, b: Box | null) {
  if (a === b) return true;
  if (!a || !b) return false;
  return Math.abs(a.top - b.top) < 1
    && Math.abs(a.left - b.left) < 1
    && Math.abs(a.width - b.width) < 1
    && Math.abs(a.height - b.height) < 1;
}

function measureSelector(selector: string): Box | null {
  const el = document.querySelector(selector);
  const rect = el?.getBoundingClientRect();
  if (!rect || rect.width <= 0) return null;
  return {
    top: Math.round(rect.top),
    left: Math.round(rect.left),
    width: Math.round(rect.width),
    height: Math.round(rect.height),
  };
}

function useTargets(selectors: string[]) {
  const key = selectors.join("|");
  const [boxes, setBoxes] = useState<(Box | null)[]>([]);

  useEffect(() => {
    const current = key.split("|").filter(Boolean);
    let alive = true;
    let frame = 0;
    let scrolled = false;
    let frames = 0;
    const measure = () => {
      if (!alive) return;
      const next = current.map(measureSelector);
      if (!scrolled) {
        const el = current
          .map((selector) => document.querySelector(selector))
          .find((node) => {
            const rect = node?.getBoundingClientRect();
            return rect && (rect.top < 8 || rect.bottom > window.innerHeight - 8);
          });
        if (el) {
          el.scrollIntoView({ block: "nearest" });
          scrolled = true;
        }
      }
      setBoxes((prev) => (prev.length === next.length && prev.every((box, i) => sameBox(box, next[i])) ? prev : next));
    };
    const followOpen = () => {
      measure();
      const missing = current.some((selector) => measureSelector(selector) === null);
      frames += 1;
      if (!alive || frames >= 30 || (!missing && frames >= 12)) return;
      frame = requestAnimationFrame(followOpen);
    };
    followOpen();
    const onChange = () => measure();
    window.addEventListener("resize", onChange);
    window.addEventListener("scroll", onChange, true);
    const view = window.visualViewport;
    view?.addEventListener("resize", onChange);
    view?.addEventListener("scroll", onChange);
    return () => {
      alive = false;
      cancelAnimationFrame(frame);
      window.removeEventListener("resize", onChange);
      window.removeEventListener("scroll", onChange, true);
      view?.removeEventListener("resize", onChange);
      view?.removeEventListener("scroll", onChange);
    };
  }, [key]);

  return boxes;
}

/** 화면에 넣는 첫 줄. 번호와 다음 줄은 빼 둠 */
function calloutTitle(copy: string): string {
  const first = copy.split("\n").map((line) => line.trim()).find(Boolean) ?? "";
  return first.replace(/^\d+\.\s*/, "");
}

export type CoachCallout = {
  selector: string;
  copy: string;
  /** 문구를 가로로 더 옮김. 음수면 왼쪽 */
  nudgeX?: number;
  /** 문구를 세로로 더 옮김. 음수면 위 */
  nudgeY?: number;
  /** 점을 가로로 더 옮김. 음수면 왼쪽 */
  dotNudgeX?: number;
};

/** 화면을 어둡게 하고, 대상의 점과 설명을 선으로 한꺼번에 잇는다. 어두운 곳을 누르면 닫힘 */
export function CoachMark({
  label,
  callouts,
  onDismiss,
}: {
  label: string;
  callouts: CoachCallout[];
  onDismiss: () => void;
}) {
  const boxes = useTargets(callouts.map((callout) => callout.selector));
  const labelRefs = useRef<(HTMLDivElement | null)[]>([]);
  const [sizes, setSizes] = useState<{ width: number; height: number }[]>([]);

  useEffect(() => {
    const previous = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") onDismiss();
    };
    window.addEventListener("keydown", onKey);
    return () => {
      document.body.style.overflow = previous;
      window.removeEventListener("keydown", onKey);
    };
  }, [onDismiss]);

  const measured = callouts.flatMap((callout, index) => {
    const box = boxes[index];
    if (!box) return [];
    return [{
      copy: callout.copy,
      target: box,
      nudgeX: callout.nudgeX ?? 0,
      nudgeY: callout.nudgeY ?? 0,
      dotNudgeX: callout.dotNudgeX ?? 0,
    }];
  });

  const measureKey = measured.map((item) => `${item.target.top}:${item.target.left}:${item.copy}`).join("|");
  useLayoutEffect(() => {
    const count = measureKey ? measureKey.split("|").length : 0;
    const next = Array.from({ length: count }, (_, index) => ({
      width: labelRefs.current[index]?.offsetWidth ?? 0,
      height: labelRefs.current[index]?.offsetHeight ?? 0,
    }));
    if (next.some((size) => size.width > 0)) {
      setSizes((prev) => (
        prev.length === next.length && prev.every((size, index) => size.width === next[index].width && size.height === next[index].height)
          ? prev
          : next
      ));
    }
  }, [measureKey]);

  if (typeof document === "undefined") return null;

  const viewport = { width: window.innerWidth, height: window.innerHeight };
  const layouts = layoutCallouts(
    measured.map((item) => item.target),
    measured.map((_, index) => sizes[index] ?? { width: 168, height: 18 }),
    viewport,
    measured.map((item) => ({ x: item.nudgeX, y: item.nudgeY, dotX: item.dotNudgeX })),
  );
  const scrim = `M0 0H${viewport.width}V${viewport.height}H0Z`;

  return createPortal(
    <div className="pointer-events-none fixed inset-0 z-[100]" role="dialog" aria-modal="true" aria-label={label}>
      <svg
        className="absolute inset-0 h-full w-full cursor-pointer"
        onClick={onDismiss}
        style={{ pointerEvents: "visiblePainted" }}
        aria-label="안내 닫기"
      >
        <path d={scrim} fill="var(--color-scrim)" fillRule="evenodd" />
      </svg>
      <svg className="pointer-events-none absolute inset-0 h-full w-full" aria-hidden>
        {layouts.map((layout, index) => {
          const [from, control, to] = layout.line;
          return (
            <path
              key={measured[index].copy}
              d={`M ${from.x} ${from.y} Q ${control.x} ${control.y} ${to.x} ${to.y}`}
              fill="none"
              stroke="var(--color-primary)"
              strokeWidth="1.5"
              strokeLinecap="round"
            />
          );
        })}
      </svg>
      {layouts.map((layout, index) => {
        const title = calloutTitle(measured[index].copy);
        return (
          <div
            key={measured[index].copy}
            ref={(node) => { labelRefs.current[index] = node; }}
            className="pointer-events-none absolute whitespace-nowrap text-[16px] font-bold leading-none text-primary"
            style={{ left: layout.label.left, top: layout.label.top }}
          >
            {title}
          </div>
        );
      })}
      <svg className="pointer-events-none absolute inset-0 h-full w-full" aria-hidden>
        {layouts.map((layout, index) => (
          <circle
            key={measured[index].copy}
            cx={layout.dot.x}
            cy={layout.dot.y}
            r="4.5"
            fill="var(--color-primary)"
            stroke="var(--color-bg)"
            strokeWidth="2"
          />
        ))}
      </svg>
    </div>,
    document.body,
  );
}
