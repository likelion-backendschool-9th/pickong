"use client";

import { useSearchParams } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { cn } from "@/shared/lib/cn";
import { SplashArt } from "../../_components/splash/SplashArt";
import { splashTotalMs } from "../../_components/splash/splashTimeline";

const SPEEDS = [1, 0.5, 0.25] as const;
const TOTAL_MS = splashTotalMs();

/**
 * 개발용 스플래시 미리보기.
 * - 다시 재생: key를 바꿔 다시 마운트하면 처음부터 재생됩니다.
 * - 시점 고정: 무대 안의 모든 CSS 애니메이션을 멈추고 그 시점(ms)으로 옮깁니다(Web Animations API). 1x 기준 시간입니다.
 */
export function SplashPreview() {
  const t = Number(useSearchParams().get("t") ?? NaN);
  const initialAt = Number.isFinite(t) ? t : null;
  const [run, setRun] = useState(0);
  const [speed, setSpeed] = useState<number>(1);
  const [hold, setHold] = useState(false);
  const [at, setAt] = useState<number | null>(initialAt);
  const stageRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (at === null) return;
    for (const animation of stageRef.current?.getAnimations({ subtree: true }) ?? []) {
      animation.pause();
      animation.currentTime = at;
    }
  }, [at, run]);

  const replay = () => {
    setAt(null);
    setRun((n) => n + 1);
  };

  return (
    <div className="flex min-h-dvh flex-col">
      <div ref={stageRef} className="relative flex-1 overflow-hidden">
        <SplashArt key={`${run}-${speed}-${hold}-${at === null}`} speed={at === null ? speed : 1} exit={!hold} />
      </div>
      <div className="space-y-3 border-t border-line bg-bg px-5 pt-4 pb-[calc(16px+env(safe-area-inset-bottom))]">
        <div className="flex items-center gap-2">
          {SPEEDS.map((value) => (
            <button
              key={value}
              type="button"
              onClick={() => {
                setSpeed(value);
                setAt(null);
              }}
              className={cn(
                "h-9 rounded-full border px-3.5 text-[13px] font-medium",
                speed === value && at === null ? "border-primary-deep bg-selected text-primary-deep" : "border-line text-ink-sub",
              )}
            >
              {value}x
            </button>
          ))}
          <label className="ml-auto flex items-center gap-1.5 text-[13px] text-ink-sub">
            <input type="checkbox" checked={hold} onChange={(e) => setHold(e.target.checked)} className="accent-primary" />
            마지막 화면 유지
          </label>
        </div>
        <label className="flex items-center gap-3 text-[13px] text-ink-sub">
          <span className="w-16 shrink-0 tabular-nums">{at === null ? "재생 중" : `${at}ms`}</span>
          <input
            type="range"
            min={0}
            max={TOTAL_MS}
            step={10}
            value={at ?? 0}
            onChange={(e) => setAt(Number(e.target.value))}
            className="flex-1 accent-primary"
            aria-label="시점 고정"
          />
        </label>
        <button type="button" onClick={replay} className="h-11 w-full rounded-control bg-primary text-[15px] font-bold text-on-primary">
          다시 재생
        </button>
        <p className="text-[12px] leading-relaxed text-ink-faint">
          실제 진입 흐름(페이지 위에서 사라지기)은 아무 화면 주소에 <code>?splash</code>를 붙여 새로고침하세요. 특정 시점은{" "}
          <code>?t=700</code>처럼 열 수도 있습니다. 움직임 줄이기는 DevTools Rendering의 prefers-reduced-motion으로 확인합니다.
        </p>
      </div>
    </div>
  );
}
