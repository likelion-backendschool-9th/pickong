"use client";

import { useEffect, useRef, useState } from "react";
import { cn } from "@/shared/lib/cn";
import { niceMax, percentOf, type Slice } from "../_lib/charts";

/**
 * 관리자 통계 차트. 구분 색은 @theme 의 chart 토큰이고, 순서대로만 쓰고 순환하지 않음.
 * 같은 항목은 어느 차트에서나 같은 색이 되도록 호출하는 쪽이 같은 순서로 넘김. 색만으로 구분하지 않고 이름과 값을 함께 보임
 */
export const SWATCH = ["bg-chart-1", "bg-chart-2", "bg-chart-3", "bg-chart-4", "bg-chart-5"] as const;
const STROKE = ["stroke-chart-1", "stroke-chart-2", "stroke-chart-3", "stroke-chart-4", "stroke-chart-5"] as const;
const FILL = ["fill-chart-1", "fill-chart-2", "fill-chart-3", "fill-chart-4", "fill-chart-5"] as const;

const swatch = (index: number, other?: boolean) => (other ? "bg-chart-other" : SWATCH[index % SWATCH.length]);

/** 가로 폭에 맞춰 다시 그리기 위한 너비 */
function useWidth(initial = 700) {
  const box = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(initial);
  useEffect(() => {
    if (!box.current) return;
    const observer = new ResizeObserver(([entry]) => setWidth(Math.max(320, Math.round(entry.contentRect.width))));
    observer.observe(box.current);
    return () => observer.disconnect();
  }, []);
  return [box, width] as const;
}

/** 전체에서 각 항목이 차지하는 비율. 가운데에 합계, 올리면 그 항목의 값, 오른쪽에 이름과 비율 */
export function Donut({
  slices, unit, totalLabel = "전체", stacked, large, formatValue,
}: { slices: Slice[]; unit: string; totalLabel?: string; stacked?: boolean; large?: boolean; formatValue?: (value: number) => string }) {
  const [active, setActive] = useState<number | null>(null);
  const total = slices.reduce((sum, s) => sum + s.value, 0);
  if (total === 0) return <p className="px-5 py-10 text-center text-[13px] text-ink-faint">아직 데이터가 없어요</p>;

  const R = 56;
  const C = 2 * Math.PI * R;
  const current = active === null ? null : slices[active];
  const displayValue = (value: number) => formatValue?.(value) ?? `${value.toLocaleString()}${unit}`;

  return (
    <div className={cn("flex gap-x-8 gap-y-4 px-5 py-5", stacked ? "flex-col items-center" : "flex-wrap items-center")}>
      <div className={cn("relative shrink-0", large ? "size-[192px]" : "size-[150px]")}>
        <svg viewBox="0 0 150 150" className="size-full -rotate-90" role="img" aria-label={`${totalLabel} ${displayValue(total)}의 비율`} onMouseLeave={() => setActive(null)}>
          <circle cx={75} cy={75} r={R} fill="none" className="stroke-fill" strokeWidth={22} />
          {slices.map((s, i) => {
            const length = (s.value / total) * C;
            const gap = slices.length > 1 ? 2 : 0;
            const dash = Math.max(0, length - gap);
            // 앞 항목들이 차지한 길이만큼 띄워서 시작
            const start = (slices.slice(0, i).reduce((sum, p) => sum + p.value, 0) / total) * C;
            return (
              <circle key={s.label} cx={75} cy={75} r={R} fill="none" strokeWidth={active === i ? 26 : 22}
                className={s.other ? "stroke-chart-other" : STROKE[i % STROKE.length]}
                strokeDasharray={`${dash} ${C - dash}`} strokeDashoffset={-start} onMouseEnter={() => setActive(i)}>
                <title>{`${s.label} ${displayValue(s.value)}`}</title>
              </circle>
            );
          })}
        </svg>
        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center text-center">
          <span className="max-w-[88px] truncate text-[12px] text-ink-faint">{current ? current.label : totalLabel}</span>
          <span className="text-[22px] leading-7 font-bold tabular-nums">{formatValue ? displayValue(current?.value ?? total) : (current?.value ?? total).toLocaleString()}</span>
          <span className="text-[12px] text-ink-faint">{current ? `${percentOf(current.value, total)}%` : formatValue ? "" : unit}</span>
        </div>
      </div>
      <ul className={cn("space-y-1.5", stacked ? "w-full" : "min-w-[200px] flex-1")}>
        {slices.map((s, i) => (
          <li key={s.label} onMouseEnter={() => setActive(i)} onMouseLeave={() => setActive(null)}
            className={cn("flex items-center gap-2.5 rounded-md px-2 py-1 text-[13px]", active === i && "bg-fill")}>
            <span className={cn("size-2.5 shrink-0 rounded-sm", swatch(i, s.other))} aria-hidden />
            <span className="min-w-0 flex-1 truncate" title={s.label}>{s.label}</span>
            <span className="shrink-0 tabular-nums text-ink-faint">{displayValue(s.value)}</span>
            <b className="w-12 shrink-0 text-right tabular-nums">{percentOf(s.value, total)}%</b>
          </li>
        ))}
      </ul>
    </div>
  );
}

const H = 260;
const PAD = { top: 12, right: 8, bottom: 24, left: 40 };

export interface Series {
  label: string;
  values: number[];
  other?: boolean;
}

/** 날마다 항목별 값을 쌓아 구성이 어떻게 변하는지 보는 면 차트. 올리면 그날의 항목별 값과 합계 */
export function StackedArea({ dates, series, unit }: { dates: string[]; series: Series[]; unit: string }) {
  const [box, W] = useWidth();
  const [hover, setHover] = useState<number | null>(null);
  if (dates.length === 0 || series.length === 0) return <p className="flex h-[260px] items-center justify-center text-[13px] text-ink-faint">기록이 없어요</p>;

  const totals = dates.map((_, i) => series.reduce((sum, s) => sum + (s.values[i] ?? 0), 0));
  const max = niceMax(Math.max(...totals));
  const step = (W - PAD.left - PAD.right) / Math.max(1, dates.length - 1);
  const x = (i: number) => PAD.left + i * step;
  const y = (v: number) => PAD.top + (H - PAD.top - PAD.bottom) * (1 - v / max);
  // 아래 항목부터 차례로 쌓음: 각 층의 아래 경계는 앞 층의 위 경계
  const tops = series.map((_, k) => dates.map((__, i) => series.slice(0, k + 1).reduce((sum, s) => sum + (s.values[i] ?? 0), 0)));
  const base = (k: number) => (k === 0 ? dates.map(() => 0) : tops[k - 1]);
  const layer = (k: number) => {
    const upper = tops[k].map((v, i) => `${i ? "L" : "M"}${x(i)},${y(v)}`).join("");
    const lower = base(k).map((v, i) => `L${x(i)},${y(v)}`).reverse().join("");
    return `${upper}${lower}Z`;
  };

  return (
    <div>
      <ul className="flex flex-wrap gap-x-4 gap-y-1 px-5 pb-1 text-[12px] text-ink-sub">
        {series.map((s, k) => (
          <li key={s.label} className="flex items-center gap-1.5"><span className={cn("size-2.5 rounded-sm", swatch(k, s.other))} aria-hidden />{s.label}</li>
        ))}
      </ul>
      <div ref={box} className="relative px-3">
        <svg viewBox={`0 0 ${W} ${H}`} className="w-full" role="img" aria-label={`일별 ${series.map((s) => s.label).join(", ")} 면 그래프`} onMouseLeave={() => setHover(null)}>
          {[0, 0.5, 1].map((r) => (
            <g key={r}>
              <line x1={PAD.left} x2={W - PAD.right} y1={y(max * r)} y2={y(max * r)} className="stroke-line" />
              <text x={PAD.left - 8} y={y(max * r) + 4} textAnchor="end" className="fill-ink-faint text-[11px] tabular-nums">{Math.round(max * r).toLocaleString()}</text>
            </g>
          ))}
          {series.map((s, k) => (
            <path key={s.label} d={layer(k)} className={cn("stroke-bg", s.other ? "fill-chart-other" : FILL[k % FILL.length])} strokeWidth={1} opacity={0.9} />
          ))}
          {hover !== null && <line x1={x(hover)} x2={x(hover)} y1={PAD.top} y2={y(0)} className="stroke-ink-faint" strokeDasharray="3 3" />}
          {dates.map((d, i) => <rect key={d} x={x(i) - step / 2} y={0} width={Math.max(step, 1)} height={H} fill="transparent" onMouseEnter={() => setHover(i)} />)}
          {[0, Math.floor((dates.length - 1) / 2), dates.length - 1].map((i) => (
            <text key={i} x={x(i)} y={H - 6} textAnchor={i === 0 ? "start" : i === dates.length - 1 ? "end" : "middle"} className="fill-ink-faint text-[11px] tabular-nums">{dates[i].slice(5)}</text>
          ))}
        </svg>
        {hover !== null && (
          <div className="pointer-events-none absolute top-0 -translate-x-1/2 rounded-md border border-line bg-bg px-3 py-2 text-[12px] whitespace-nowrap shadow-sm tabular-nums"
            style={{ left: `${Math.min(88, Math.max(12, (x(hover) / W) * 100))}%` }}>
            <p className="mb-1 text-ink-faint">{dates[hover].slice(5)}</p>
            {[...series].reverse().map((s, r) => {
              const k = series.length - 1 - r;
              return (
                <p key={s.label} className="flex items-center justify-between gap-4">
                  <span className="flex items-center gap-1.5"><span className={cn("size-2 rounded-sm", swatch(k, s.other))} aria-hidden />{s.label}</span>
                  <b>{(s.values[hover] ?? 0).toLocaleString()}{unit}</b>
                </p>
              );
            })}
            <p className="mt-1 flex justify-between gap-4 border-t border-line pt-1"><span className="text-ink-faint">합계</span><b>{totals[hover].toLocaleString()}{unit}</b></p>
          </div>
        )}
      </div>
    </div>
  );
}

/** 기간별 값을 세로 막대로. 막대 위에 값을 바로 적고 가장 큰 막대를 진하게 */
export function Columns({ items, unit }: { items: { label: string; value: number }[]; unit: string }) {
  if (items.length === 0) return <p className="px-5 py-10 text-center text-[13px] text-ink-faint">아직 데이터가 없어요</p>;
  const max = Math.max(...items.map((i) => i.value), 1);
  const peak = items.findIndex((i) => i.value === max);
  return (
    <div className="px-5 pt-3 pb-4" role="img" aria-label={items.map((i) => `${i.label} ${i.value}${unit}`).join(", ")}>
      <div className="flex h-44 items-end gap-2">
        {items.map((item, i) => (
          <div key={item.label} className="flex h-full min-w-0 flex-1 flex-col items-center justify-end gap-1" title={`${item.label} ${item.value.toLocaleString()}${unit}`}>
            <span className={cn("text-[12px] tabular-nums", item.value === 0 ? "text-ink-faint" : "font-medium")}>{item.value.toLocaleString()}</span>
            <div className={cn("w-full max-w-10 rounded-t-sm", i === peak ? "bg-chart-1" : "bg-chart-1/45")} style={{ height: `${Math.max((item.value / max) * 100, item.value === 0 ? 1 : 3)}%`, maxHeight: "calc(100% - 20px)" }} />
          </div>
        ))}
      </div>
      <div className="mt-1.5 flex gap-2 border-t border-line pt-1.5">
        {items.map((item) => <span key={item.label} className="min-w-0 flex-1 truncate text-center text-[12px] text-ink-faint">{item.label}</span>)}
      </div>
    </div>
  );
}

/** 한 항목 안에서 몇 가지 값이 어떻게 나뉘는지 보는 가로 막대. 항목마다 길이는 같은 기준 */
export function SplitBar({ parts, total }: { parts: { label: string; value: number }[]; total: number }) {
  return (
    <div className="flex h-2 w-full overflow-hidden rounded-full bg-fill" role="img" aria-label={parts.map((p) => `${p.label} ${p.value}`).join(", ")}>
      {parts.map((p, i) => <div key={p.label} className={cn("h-full border-r-2 border-bg last:border-0", SWATCH[i % SWATCH.length])} style={{ width: `${total > 0 ? (p.value / total) * 100 : 0}%` }} title={`${p.label} ${p.value.toLocaleString()}`} />)}
    </div>
  );
}
