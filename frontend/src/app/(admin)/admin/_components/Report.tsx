import type { ReactNode } from "react";
import { cn } from "@/shared/lib/cn";

/** 읽기 전용 통계 화면의 제목과 카드 */
export function ReportPage({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">{title}</h1>
      <div className="mt-6 space-y-4">{children}</div>
    </div>
  );
}

export function ReportCard({ title, note, children }: { title: string; note?: string; children: ReactNode }) {
  return (
    <section className="min-w-0 overflow-hidden rounded-lg border border-line bg-bg">
      <div className="flex items-center justify-between gap-3 border-b border-line px-5 py-3">
        <h2 className="text-[14px] font-bold">{title}</h2>
        {note && <p className="text-[12px] text-ink-faint">{note}</p>}
      </div>
      {children}
    </section>
  );
}

/** 가장 큰 값을 꽉 찬 막대로 보는 순위 목록 */
export function RankList({ rows, unit, empty = "아직 데이터가 없어요" }: { rows: { name: string; count: number }[]; unit: string; empty?: string }) {
  if (rows.length === 0) return <p className="px-5 py-8 text-center text-[13px] text-ink-faint">{empty}</p>;
  const max = Math.max(...rows.map((r) => r.count), 1);
  return (
    <ul className="space-y-3 px-5 py-4">
      {rows.map((row) => (
        <li key={row.name}>
          <p className="flex justify-between gap-3 text-[13px]">
            <span className="min-w-0 truncate">{row.name}</span>
            <span className="shrink-0 text-ink-faint tabular-nums">{row.count.toLocaleString()}{unit}</span>
          </p>
          <div className="mt-1 h-1.5 rounded-full bg-fill">
            <div className={cn("h-full rounded-full bg-admin-gauge")} style={{ width: `${(row.count / max) * 100}%` }} />
          </div>
        </li>
      ))}
    </ul>
  );
}
