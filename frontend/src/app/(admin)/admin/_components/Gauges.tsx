"use client";

import { useState } from "react";
import { cn } from "@/shared/lib/cn";

/** 비율 하나를 보여 주는 도넛 카드. 분모가 0이면 비율을 만들지 않음 */
export function Ring({ label, part, whole, unit }: { label: string; part?: number; whole?: number; unit: string }) {
  const ratio = part !== undefined && whole ? Math.min(1, part / whole) : null;
  const percent = ratio === null ? null : Math.round(ratio * 100);
  const r = 52;
  const length = 2 * Math.PI * r;
  return (
    <section className="flex flex-col items-center rounded-lg border border-line bg-bg px-4 pt-4 pb-4">
      <h2 className="self-start text-[13px] font-medium text-ink-sub">{label}</h2>
      <div className="relative mt-3 size-[124px]">
        <svg viewBox="0 0 124 124" className="size-full -rotate-90 text-primary" role="img" aria-label={`${label} ${percent === null ? "계산할 값 없음" : `${percent}%`}`}>
          <circle cx={62} cy={62} r={r} fill="none" strokeWidth={8} className="stroke-fill" />
          {ratio !== null && ratio > 0 && (
            <circle cx={62} cy={62} r={r} fill="none" stroke="currentColor" strokeWidth={8} strokeLinecap="round" strokeDasharray={`${length * ratio} ${length}`} />
          )}
        </svg>
        <p className="absolute inset-0 flex items-center justify-center text-[28px] font-bold tracking-[-1px] tabular-nums" aria-hidden>
          {percent ?? "-"}
          {percent !== null && <span className="ml-0.5 text-[14px] font-medium text-ink-faint">%</span>}
        </p>
      </div>
      <p className="mt-3 text-[12px] text-ink-faint tabular-nums">
        {part === undefined || whole === undefined ? (
          "확인 불가"
        ) : (
          <>
            <b className="text-ink">{part.toLocaleString()}</b> / {whole.toLocaleString()}
            {unit}
          </>
        )}
      </p>
    </section>
  );
}

/** 눈금이 깔끔하도록 최댓값을 올림. 절반 눈금도 정수가 되게 짝수로 맞춤 */
function niceMax(value: number) {
  const unit = 10 ** Math.floor(Math.log10(Math.max(value, 4)));
  const top = Math.ceil(Math.max(value, 4) / unit) * unit;
  return top % 2 ? top + 1 : top;
}

const sum = (days: { count: number }[]) => days.reduce((total, d) => total + d.count, 0);

/** 일별 막대. 오늘만 진하게 그리고, 가리킨 날의 값을 위에 보여 줌 */
export function DailyBars({ days, unit }: { days?: { date: string; count: number }[]; unit: string }) {
  const [hover, setHover] = useState<number | null>(null);
  if (!days || days.length === 0) return <p className="flex h-44 items-center justify-center text-[13px] text-ink-faint">확인 불가</p>;

  const max = niceMax(Math.max(...days.map((d) => d.count)));
  const recent = sum(days.slice(-7));
  const before = sum(days.slice(-14, -7));
  // 앞 7일이 0이면 증감률을 만들 수 없음
  const change = before > 0 ? Math.round(((recent - before) / before) * 100) : null;
  const shown = hover === null ? null : days[hover];
  const active = hover ?? days.length - 1;

  return (
    <>
      <div className="flex items-baseline gap-2">
        <p className="text-[24px] font-bold tracking-[-0.5px] tabular-nums">
          {(shown ? shown.count : sum(days)).toLocaleString()}
          <span className="ml-0.5 text-[13px] font-medium text-ink-faint">{unit}</span>
        </p>
        <p className="text-[12px] text-ink-faint tabular-nums">{shown ? shown.date.slice(5) : "14일 합계"}</p>
        {!shown && change !== null && (
          <p className={cn("ml-auto text-[12px] font-medium tabular-nums", change >= 0 ? "text-primary" : "text-danger")}>
            {change >= 0 ? "▲" : "▼"} {Math.abs(change)}% <span className="font-normal text-ink-faint">이전 7일 대비</span>
          </p>
        )}
      </div>

      <div className="mt-4 flex gap-2">
        <div className="flex h-28 flex-col justify-between text-right text-[10px] leading-none text-ink-faint tabular-nums" aria-hidden>
          <span>{max.toLocaleString()}</span>
          <span>{(max / 2).toLocaleString()}</span>
          <span>0</span>
        </div>
        <div className="relative h-28 flex-1" onMouseLeave={() => setHover(null)}>
          <div className="absolute inset-0 flex flex-col justify-between" aria-hidden>
            <span className="border-t border-dashed border-line" />
            <span className="border-t border-dashed border-line" />
            <span className="border-t border-line" />
          </div>
          <div className="relative flex h-full items-end">
            {days.map((d, i) => (
              <div key={d.date} className="flex h-full flex-1 items-end justify-center" onMouseEnter={() => setHover(i)}>
                <div
                  className={cn("w-[55%] max-w-3 rounded-t-full bg-primary transition-opacity", i === active ? "opacity-100" : "opacity-30")}
                  style={{ height: `${(d.count / max) * 100}%` }}
                />
              </div>
            ))}
          </div>
        </div>
      </div>
      <div className="mt-1.5 flex justify-between pl-7 text-[11px] text-ink-faint tabular-nums">
        <span>{days[0].date.slice(5)}</span>
        <span>{days[days.length - 1].date.slice(5)}</span>
      </div>
    </>
  );
}

/** 유입 경로: 항목 길이로 비교하는 가로 막대 */
export function SourceBars({ sources }: { sources?: { source: string | null; count: number }[] }) {
  if (!sources || sources.length === 0) return <p className="px-5 py-8 text-center text-[13px] text-ink-faint">{sources ? "아직 기록이 없어요" : "확인 불가"}</p>;
  const total = sources.reduce((sum, s) => sum + s.count, 0);
  return (
    <ul className="space-y-3 px-5 py-4">
      {sources.map((s) => (
        <li key={s.source ?? "direct"}>
          <div className="flex justify-between gap-3 text-[13px]">
            <span className="truncate">{s.source ?? "직접 방문"}</span>
            <span className="shrink-0 text-ink-faint tabular-nums">
              {s.count.toLocaleString()} · {Math.round((s.count / total) * 100)}%
            </span>
          </div>
          <div className="mt-1 h-1.5 rounded-full bg-fill">
            <div className="h-full rounded-full bg-primary-deep" style={{ width: `${(s.count / total) * 100}%` }} />
          </div>
        </li>
      ))}
    </ul>
  );
}
