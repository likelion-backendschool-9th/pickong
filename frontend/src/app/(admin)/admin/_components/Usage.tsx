import type { UsageMetric, UsageTrend } from "../_api/operationsApi";
import { cn } from "@/shared/lib/cn";

export const PERIODS = [7, 30, 90] as const;

export const total = (trend: UsageTrend | undefined, keys: UsageMetric[]) =>
  trend?.daily.reduce((sum, day) => sum + keys.reduce((s, key) => s + day[key], 0), 0);

export const previousTotal = (trend: UsageTrend | undefined, keys: UsageMetric[]) =>
  trend && keys.reduce((sum, key) => sum + trend.previous[key], 0);

export const series = (trend: UsageTrend | undefined, key: UsageMetric) => trend?.daily.map((d) => ({ date: d.date, count: d[key] }));

/** 앞 기간 대비 증감률. 앞 기간이 0이면 비율을 만들지 않음 */
export function changeRate(now: number | undefined, before: number | undefined) {
  if (now === undefined || !before) return null;
  return Math.round(((now - before) / before) * 100);
}

/** 기다린 날 수. 하루가 안 됐으면 0 */
export function waitingDays(since: string | null | undefined, now = Date.now()) {
  return since ? Math.max(0, Math.floor((now - new Date(since).getTime()) / 86_400_000)) : null;
}

export function PeriodTabs({ value, onChange }: { value: number; onChange: (days: number) => void }) {
  return (
    <div className="flex overflow-hidden rounded-lg border border-line text-[13px]" role="group" aria-label="기간 선택">
      {PERIODS.map((days) => (
        <button key={days} type="button" aria-pressed={value === days} onClick={() => onChange(days)}
          className={cn("border-r border-line px-3 py-1.5 last:border-0", value === days ? "bg-primary font-bold text-white" : "text-ink-sub hover:bg-fill")}>
          {days}일
        </button>
      ))}
    </div>
  );
}

/** 앞 기간 대비 증감. 비교할 기록이 없으면 그렇게 알림 */
export function Delta({ value, before, goodWhenDown }: { value?: number; before?: number; goodWhenDown?: boolean }) {
  const rate = changeRate(value, before);
  if (rate === null) return <span className="text-[12px] text-ink-faint">{value === undefined ? "" : "비교 기록 없음"}</span>;
  // 앞 기간과 같으면 좋고 나쁨이 없으므로 색을 주지 않음
  if (rate === 0) return <span className="text-[12px] text-ink-faint">변화 없음</span>;
  return (
    <span className={cn("rounded-full px-1.5 py-0.5 text-[11px] font-bold tabular-nums", (rate >= 0) !== !!goodWhenDown ? "bg-primary/10 text-primary" : "bg-danger-soft text-danger")}>
      {rate >= 0 ? "▲" : "▼"} {Math.abs(rate)}%
    </span>
  );
}

/** 누르면 아래 큰 그래프가 이 지표로 바뀌는 숫자 칸 */
export function MetricTab({ label, value, before, unit, selected, onSelect }: { label: string; value?: number; before?: number; unit: string; selected: boolean; onSelect: () => void }) {
  return (
    <button type="button" aria-pressed={selected} onClick={onSelect}
      className={cn("border-t-2 px-5 py-4 text-left transition-colors", selected ? "border-t-primary bg-bg" : "border-t-transparent bg-fill/50 hover:bg-fill")}>
      <span className={cn("block text-[13px]", selected ? "font-bold text-ink" : "text-ink-sub")}>{label}</span>
      <span className="mt-1.5 flex flex-wrap items-center gap-x-2">
        <span className="text-[28px] leading-9 font-bold tracking-[-0.8px] tabular-nums">
          {value === undefined ? "-" : value.toLocaleString()}
          {value !== undefined && <span className="ml-0.5 text-[13px] font-medium text-ink-faint">{unit}</span>}
        </span>
        <Delta value={value} before={before} />
      </span>
    </button>
  );
}

/** 축 없이 흐름만 보여 주는 작은 선. 값은 옆의 숫자로 읽음 */
export function Sparkline({ days }: { days?: { count: number }[] }) {
  if (!days || days.length < 2) return <div className="h-10" />;
  const max = Math.max(...days.map((d) => d.count), 1);
  const line = days.map((d, i) => `${i ? "L" : "M"}${(i / (days.length - 1)) * 100},${30 - (d.count / max) * 28}`).join("");
  return (
    <svg viewBox="0 0 100 32" preserveAspectRatio="none" className="h-10 w-full text-primary" aria-hidden>
      <path d={`${line}L100,32L0,32Z`} fill="currentColor" opacity={0.08} />
      <path d={line} fill="none" stroke="currentColor" strokeWidth={1.5} vectorEffect="non-scaling-stroke" />
    </svg>
  );
}

/** 가입한 회원이 첫 행동까지 가는 비율 */
export function Activation({ data }: { data?: UsageTrend["activation"] }) {
  if (!data) return <p className="px-5 py-8 text-center text-[13px] text-ink-faint">확인 불가</p>;
  if (data.signups === 0) return <p className="px-5 py-8 text-center text-[13px] text-ink-faint">이 기간에 가입한 회원이 없어요</p>;
  const rows = [
    { label: "가입", count: data.signups },
    { label: "장소를 저장함", count: data.savedPlace },
    { label: "게시물을 올림", count: data.posted },
  ];
  return (
    <ul className="space-y-3 px-5 py-4">
      {rows.map((row) => {
        const percent = Math.round((row.count / data.signups) * 100);
        return (
          <li key={row.label}>
            <p className="flex justify-between text-[13px]">
              <span>{row.label}</span>
              <span className="tabular-nums"><b>{percent}%</b> <span className="text-ink-faint">{row.count.toLocaleString()}명</span></span>
            </p>
            <div className="mt-1 h-2 rounded-full bg-fill">
              <div className="h-full rounded-full bg-admin-gauge" style={{ width: `${percent}%` }} />
            </div>
          </li>
        );
      })}
    </ul>
  );
}

export function AiCost({ data }: { data?: UsageTrend["ai"] }) {
  if (!data) return <p className="px-5 py-8 text-center text-[13px] text-ink-faint">확인 불가</p>;
  const success = data.runs ? Math.round(((data.runs - data.failures) / data.runs) * 100) : null;
  const money = (value: number) => `$${value.toFixed(2)}`;
  return (
    <dl className="grid grid-cols-3 gap-3 px-5 py-4">
      {[
        { label: "예상 비용", value: money(data.costUsd), hint: `이전 ${money(data.previousCostUsd)}` },
        { label: "호출", value: data.runs.toLocaleString(), hint: `실패 ${data.failures}` },
        { label: "성공률", value: success === null ? "-" : `${success}%`, hint: "" },
      ].map((item) => (
        <div key={item.label}>
          <dt className="text-[12px] text-ink-faint">{item.label}</dt>
          <dd className="text-[18px] font-bold tabular-nums">{item.value}</dd>
          <dd className="h-4 text-[11px] text-ink-faint tabular-nums">{item.hint}</dd>
        </div>
      ))}
    </dl>
  );
}
