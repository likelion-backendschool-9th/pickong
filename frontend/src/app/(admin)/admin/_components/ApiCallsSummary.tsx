"use client";

import Link from "next/link";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { useApiUsage } from "../_api/apiUsageApi";
import { limitState } from "../_lib/apiUsage";

/** 대시보드 요약. 자세한 관리는 운영 상태 화면 */
export function ApiCallsSummary() {
  const { data, isError } = useApiUsage();
  if (!data) return <p className="px-5 pb-4 text-[13px] text-ink-faint">{isError ? "아직 집계가 연결되지 않았어요." : "불러오는 중이에요."}</p>;
  return (
    <div className="pb-3">
      <table className="w-full text-[13px] tabular-nums">
        <thead>
          <tr className="text-[11px] text-ink-faint">
            <th className="px-5 py-1 text-left font-medium">API</th>
            <th className="px-2 py-1 text-right font-medium">오늘</th>
            <th className="px-5 py-1 text-right font-medium">이번 달</th>
          </tr>
        </thead>
        <tbody>
          {data.apis.map((api) => {
            const state = limitState(api.month, api.monthlyLimit);
            return (
              <tr key={api.id} className="border-t border-line">
                <td className="px-5 py-2.5">
                  {api.name}
                  {api.blocked && <span className="ml-1 text-[11px] font-bold text-danger">차단 중</span>}
                </td>
                <td className="px-2 py-2.5 text-right">{api.today.toLocaleString()}</td>
                <td className={cn("px-5 py-2.5 text-right font-bold", state?.level === "warn" && "text-warning", state?.level === "over" && "text-danger")}>
                  {api.month.toLocaleString()}
                  {state && state.level !== "ok" && <span className="ml-1 text-[11px]">한도 {state.percent}%</span>}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
      <Link href={routes.adminStatus()} className="mt-1 block px-5 text-[12px] text-primary-deep hover:underline">운영 상태에서 보기</Link>
    </div>
  );
}
