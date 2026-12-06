/** 비율 하나를 보여 주는 작은 도넛. 분모가 0이면 비율을 만들지 않음 */
export function Ring({ label, part, whole, unit }: { label: string; part?: number; whole?: number; unit: string }) {
  const ratio = part !== undefined && whole ? Math.min(1, part / whole) : null;
  const percent = ratio === null ? null : Math.round(ratio * 100);
  const r = 30;
  const length = 2 * Math.PI * r;
  return (
    <div className="flex items-center gap-3 px-5 py-4">
      <div className="relative size-[68px] shrink-0">
        <svg viewBox="0 0 68 68" className="size-full -rotate-90 text-admin-gauge" role="img" aria-label={`${label} ${percent === null ? "계산할 값 없음" : `${percent}%`}`}>
          <circle cx={34} cy={34} r={r} fill="none" strokeWidth={6} className="stroke-fill" />
          {ratio !== null && ratio > 0 && (
            <circle cx={34} cy={34} r={r} fill="none" stroke="currentColor" strokeWidth={6} strokeLinecap="round" strokeDasharray={`${length * ratio} ${length}`} />
          )}
        </svg>
        <p className="absolute inset-0 flex items-center justify-center text-[15px] font-bold tabular-nums" aria-hidden>
          {percent === null ? "-" : `${percent}%`}
        </p>
      </div>
      <div className="min-w-0">
        <p className="text-[13px] font-medium">{label}</p>
        <p className="mt-0.5 text-[12px] text-ink-faint tabular-nums">
          {part === undefined || whole === undefined ? "확인 불가" : `${part.toLocaleString()} / ${whole.toLocaleString()}${unit}`}
        </p>
      </div>
    </div>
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
            <div className="h-full rounded-full bg-admin-gauge" style={{ width: `${(s.count / total) * 100}%` }} />
          </div>
        </li>
      ))}
    </ul>
  );
}
