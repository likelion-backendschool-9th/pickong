/** 비율 하나를 보여 주는 도넛. 분모가 0이면 비율을 만들지 않음 */
export function Ring({ label, part, whole, unit }: { label: string; part?: number; whole?: number; unit: string }) {
  const ratio = part !== undefined && whole ? Math.min(1, part / whole) : null;
  const r = 34;
  const length = 2 * Math.PI * r;
  return (
    <div className="flex items-center gap-4 px-5 py-4">
      <svg viewBox="0 0 88 88" className="size-[88px] shrink-0 text-primary-deep" role="img" aria-label={`${label} ${ratio === null ? "계산할 값 없음" : `${Math.round(ratio * 100)}%`}`}>
        <circle cx={44} cy={44} r={r} fill="none" strokeWidth={9} className="stroke-line" />
        {ratio !== null && ratio > 0 && (
          <circle cx={44} cy={44} r={r} fill="none" stroke="currentColor" strokeWidth={9} strokeLinecap="round" strokeDasharray={`${length * ratio} ${length}`} transform="rotate(-90 44 44)" />
        )}
        <text x={44} y={49} textAnchor="middle" className="fill-ink text-[16px] font-bold tabular-nums">
          {ratio === null ? "-" : `${Math.round(ratio * 100)}%`}
        </text>
      </svg>
      <div className="min-w-0">
        <p className="text-[13px] font-bold">{label}</p>
        <p className="mt-0.5 text-[12px] text-ink-faint tabular-nums">
          {part === undefined || whole === undefined ? "확인 불가" : `${part.toLocaleString()} / ${whole.toLocaleString()}${unit}`}
        </p>
      </div>
    </div>
  );
}

/** 일별 막대. 값은 마우스를 올리면 보이고 합계는 위에 적음 */
export function DailyBars({ days, unit }: { days?: { date: string; count: number }[]; unit: string }) {
  if (!days || days.length === 0) return <p className="flex h-28 items-center justify-center text-[13px] text-ink-faint">확인 불가</p>;
  const max = Math.max(1, ...days.map((d) => d.count));
  return (
    <>
      <p className="text-[22px] font-bold tabular-nums">
        {days.reduce((sum, d) => sum + d.count, 0).toLocaleString()}
        <span className="ml-0.5 text-[13px] font-medium text-ink-faint">{unit}</span>
      </p>
      <div className="mt-3 flex h-24 items-end gap-0.5 border-b border-line">
        {days.map((d) => (
          <div key={d.date} title={`${d.date.slice(5)} · ${d.count.toLocaleString()}${unit}`} className="group flex h-full flex-1 items-end">
            <div className="w-full rounded-t-[3px] bg-primary-deep group-hover:opacity-70" style={{ height: `${(d.count / max) * 100}%` }} />
          </div>
        ))}
      </div>
      <div className="mt-1 flex justify-between text-[11px] text-ink-faint tabular-nums">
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
