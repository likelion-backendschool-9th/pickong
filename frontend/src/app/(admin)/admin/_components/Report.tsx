import type { ReactNode } from "react";
import { cn } from "@/shared/lib/cn";
import { Thumb } from "@/shared/ui/display";

/** 읽기 전용 통계 화면의 제목과 카드. description 은 제목 밑 설명, aside 는 오른쪽 위 조작(기간 선택 등) */
export function ReportPage({ title, description, aside, children }: { title: string; description?: string; aside?: ReactNode; children: ReactNode }) {
  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">{title}</h1>
          {description && <p className="mt-1 text-[13px] text-ink-sub">{description}</p>}
        </div>
        {aside}
      </div>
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

/** 가장 큰 값을 꽉 찬 막대로 보는 순위 목록. imageUrl 을 주면(없으면 null) 이름 옆에 사진 칸을 보임 */
export function RankList({ rows, unit, empty = "아직 데이터가 없어요" }: { rows: { name: string; count: number; imageUrl?: string | null }[]; unit: string; empty?: string }) {
  if (rows.length === 0) return <p className="px-5 py-8 text-center text-[13px] text-ink-faint">{empty}</p>;
  const max = Math.max(...rows.map((r) => r.count), 1);
  return (
    <ul className="space-y-3 px-5 py-4">
      {rows.map((row, i) => (
        <li key={row.name} className="flex items-center gap-3">
          <span className={cn("flex size-6 shrink-0 items-center justify-center rounded-full text-[12px] font-bold tabular-nums", i < 3 ? "bg-admin-gauge text-white" : "bg-fill text-ink-faint")}>{i + 1}</span>
          {row.imageUrl !== undefined && <Thumb src={row.imageUrl} alt="" className="size-10" />}
          <div className="min-w-0 flex-1">
            <p className="flex justify-between gap-3 text-[13px]">
              <span className="min-w-0 truncate">{row.name}</span>
              <span className="shrink-0 text-ink-faint tabular-nums">{row.count.toLocaleString()}{unit}</span>
            </p>
            <div className="mt-1 h-1.5 rounded-full bg-fill">
              <div className="h-full rounded-full bg-admin-gauge" style={{ width: `${(row.count / max) * 100}%` }} />
            </div>
          </div>
        </li>
      ))}
    </ul>
  );
}
