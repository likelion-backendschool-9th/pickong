"use client";

import { useState } from "react";
import { cn } from "@/shared/lib/cn";
import { useHeatmap } from "../_api/operationsApi";
import { level } from "../_lib/regionMap";

const DAYS = ["월", "화", "수", "목", "금", "토", "일"];
const TONES = ["bg-fill", "bg-primary/25", "bg-primary/45", "bg-primary/70", "bg-primary"];

/** 요일과 시간대별 활동. 진할수록 많음 */
export function Heatmap({ days }: { days: number }) {
  const { data, isError } = useHeatmap(days);
  const [hover, setHover] = useState<{ day: number; hour: number } | null>(null);
  if (!data) return <p className="border-t border-line px-5 py-10 text-center text-[13px] text-ink-faint">{isError ? "확인 불가" : "불러오는 중"}</p>;

  const counts = new Map(data.cells.map((c) => [`${c.dayOfWeek}-${c.hour}`, c.count]));
  const max = Math.max(0, ...data.cells.map((c) => c.count));
  const peak = data.cells.reduce<(typeof data.cells)[number] | null>((best, c) => (!best || c.count > best.count ? c : best), null);
  const shown = hover ? { dayOfWeek: hover.day, hour: hover.hour, count: counts.get(`${hover.day}-${hover.hour}`) ?? 0 } : peak;

  return (
    <div className="border-t border-line px-5 py-4">
      <p className="mb-3 text-[13px] text-ink-sub tabular-nums">
        {shown ? (
          <>
            {hover ? "" : "가장 활발한 때 "}
            <b className="text-ink">{DAYS[shown.dayOfWeek - 1]}요일 {shown.hour}시</b> {shown.count.toLocaleString()}건
          </>
        ) : "아직 활동이 없어요"}
      </p>
      <div className="grid grid-cols-[20px_repeat(24,minmax(0,1fr))] gap-[3px]" onMouseLeave={() => setHover(null)}>
        {DAYS.map((label, d) => (
          <div key={label} className="contents">
            <span className="self-center text-[11px] text-ink-faint">{label}</span>
            {Array.from({ length: 24 }, (_, hour) => {
              const count = counts.get(`${d + 1}-${hour}`) ?? 0;
              return (
                <span key={hour} title={`${label}요일 ${hour}시 ${count}건`} onMouseEnter={() => setHover({ day: d + 1, hour })}
                  className={cn("h-6 rounded-[3px]", TONES[level(count, max)], hover?.day === d + 1 && hover.hour === hour && "ring-1 ring-ink")} />
              );
            })}
          </div>
        ))}
        <span />
        {Array.from({ length: 24 }, (_, hour) => (
          <span key={hour} className="text-center text-[10px] text-ink-faint tabular-nums">{hour % 3 === 0 ? hour : ""}</span>
        ))}
      </div>
    </div>
  );
}
