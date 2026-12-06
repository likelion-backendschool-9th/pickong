import type { ReactNode } from "react";

/** 숫자 하나와 앞 기간 대비, 설명을 보여 주는 칸. 눌러서 바꾸는 칸이 아님 */
/** text 는 숫자가 아니라 이름을 보일 때라 글자를 줄이고 긴 이름은 두 줄까지 */
export function StatTile({ label, value, unit, delta, note, text }: { label: string; value: string; unit?: string; delta?: ReactNode; note?: ReactNode; text?: boolean }) {
  return (
    <div className="bg-bg px-5 py-4">
      <p className="text-[13px] text-ink-sub">{label}</p>
      <p className="mt-1.5 flex flex-wrap items-center gap-x-2">
        <span className={text ? "line-clamp-2 text-[18px] leading-9 font-bold break-all" : "text-[28px] leading-9 font-bold tracking-[-0.8px] tabular-nums"}>
          {value}
          {unit && value !== "-" && <span className="ml-0.5 text-[13px] font-medium text-ink-faint">{unit}</span>}
        </span>
        {delta}
      </p>
      {note && <p className="mt-1 text-[12px] leading-4 text-ink-faint">{note}</p>}
    </div>
  );
}

/** 칸 여러 개를 구분선으로 묶는 줄 */
export function StatRow({ children }: { children: ReactNode }) {
  return <div className="grid gap-px overflow-hidden rounded-lg border border-line bg-line sm:grid-cols-2 lg:grid-cols-4">{children}</div>;
}
