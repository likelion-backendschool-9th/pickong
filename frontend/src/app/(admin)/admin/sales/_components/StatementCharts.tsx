"use client";

import { useState } from "react";
import { cn } from "@/shared/lib/cn";
import type { SalesStatement } from "../_api/salesApi";
import { statementStats, won } from "../_lib/salesReport";
import { MonthlyLine } from "./MonthlyLine";

const METRICS = [
  { key: "netFee", label: "회사 매출" },
  { key: "net", label: "순 거래액" },
  { key: "refund", label: "환불액" },
] as const;

const percent = (rate: number) => `${(rate * 100).toFixed(1)}%`;

/** 매출표 위의 요약 수치와 월별 그래프. 인쇄본에는 넣지 않음 */
export function StatementCharts({ statement }: { statement: SalesStatement }) {
  const [metric, setMetric] = useState<(typeof METRICS)[number]["key"]>("netFee");
  const stats = statementStats(statement);
  const label = METRICS.find((m) => m.key === metric)!.label;
  const month = (value: string) => `${Number(value.slice(5))}월`;

  const tiles = [
    {
      name: "최근 마감 달 회사 매출",
      value: stats.last ? won(stats.last.netFee) : "-",
      note: !stats.last ? "마감한 달 없음" : stats.change === null ? month(stats.last.month)
        : `${month(stats.last.month)}, 전달보다 ${stats.change >= 0 ? "+" : ""}${percent(stats.change)}`,
    },
    { name: "이번 달 회사 매출", value: stats.current ? won(stats.current.netFee) : "-", note: stats.current ? "진행 중" : "지난 해" },
    { name: "월평균 회사 매출", value: stats.average === null ? "-" : won(stats.average), note: `마감 ${stats.closedCount}개월 기준` },
    { name: "가장 높은 달", value: stats.best ? won(stats.best.netFee) : "-", note: stats.best ? month(stats.best.month) : "마감한 달 없음" },
    { name: "환불 비율", value: stats.refundRate === null ? "-" : percent(stats.refundRate), note: "환불액 / 총 거래액" },
  ];

  return (
    <div className="border-b border-line print:hidden">
      <dl className="grid grid-cols-2 gap-2 px-5 py-4 lg:grid-cols-5">
        {tiles.map((tile) => (
          <div key={tile.name} className="rounded-lg border border-line px-3 py-2">
            <dt className="text-[12px] text-ink-sub">{tile.name}</dt>
            <dd className="text-[18px] font-bold tabular-nums">{tile.value}</dd>
            <dd className="text-[11px] text-ink-faint">{tile.note}</dd>
          </div>
        ))}
      </dl>
      <div className="flex flex-wrap items-center justify-between gap-2 px-5">
        <h3 className="text-[13px] font-bold">월별 {label} (원)</h3>
        <div className="flex gap-1">
          {METRICS.map((m) => (
            <button key={m.key} type="button" aria-pressed={metric === m.key} onClick={() => setMetric(m.key)}
              className={cn("rounded-md border px-2.5 py-1 text-[12px]", metric === m.key ? "border-primary bg-primary font-bold text-white" : "border-line text-ink-sub")}>
              {m.label}
            </button>
          ))}
        </div>
      </div>
      <div className="px-5 pt-1 pb-3">
        <MonthlyLine label={label} months={statement.months.map((m) => ({ month: m.month, value: m[metric], closed: m.closed }))} />
      </div>
    </div>
  );
}
