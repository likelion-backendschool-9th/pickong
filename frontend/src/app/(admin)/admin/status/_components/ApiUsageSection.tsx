"use client";

import { useState } from "react";
import { cn } from "@/shared/lib/cn";
import { Button } from "@/shared/ui/Button";
import { Badge, Notice, Skeleton } from "@/shared/ui/display";
import { useApiUsage } from "../../_api/apiUsageApi";
import { apisOverThreshold, limitState } from "../../_lib/apiUsage";
import { useAdminSession } from "../../_lib/adminSession";
import { can } from "../../_lib/permissions";
import { downloadCsv } from "../../_lib/csv";
import { LimitSheet } from "./LimitSheet";

const BAR = { ok: "bg-admin-gauge", warn: "bg-warning", over: "bg-danger" } as const;

/** 유료 API별 호출 횟수, 실패, 한도 사용률 */
export function ApiUsageSection() {
  const { data, isError } = useApiUsage();
  const canEdit = can(useAdminSession()?.role, "MANAGE_API_LIMITS");
  const [editing, setEditing] = useState<string | null>(null);
  const target = data?.apis.find((api) => api.id === editing);
  const over = apisOverThreshold(data?.apis ?? []);

  return (
    <section className="mt-6 overflow-hidden rounded-lg border border-line">
      <div className="flex items-center justify-between gap-3 border-b border-line px-5 py-3">
        <h2 className="text-[15px] font-bold">유료 API 호출</h2>
        <Button size="sm" variant="outline" disabled={!data}
          onClick={() => data && downloadCsv("유료API", ["API", "용도", "날짜", "호출"],
            data.apis.flatMap((api) => api.daily.map((day) => [api.name, api.purpose, day.date, day.count])))}>
          CSV 내려받기
        </Button>
      </div>
      {over.length > 0 && (
        <Notice tone="danger" className="mx-5 mt-3">
          {over.map((api) => `${api.name} ${limitState(api.month, api.monthlyLimit)?.percent}%`).join(", ")}: 월 한도의 80%를 넘었어요.
        </Notice>
      )}
      {data && !data.alertConfigured && (
        <p className="px-5 pt-3 text-[12px] text-danger">Discord 알림 주소가 없어 한도 알림이 전송되지 않아요.</p>
      )}
      {!data ? (
        isError ? <p className="px-5 py-8 text-center text-[13px] text-ink-faint">API 사용량을 불러오지 못했어요.</p> : <Skeleton className="m-5 h-32" />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th>API</th>
                <th className="text-right">오늘</th>
                <th className="text-right">이번 달</th>
                <th className="text-right">실패 (이번 달)</th>
                <th>월 한도</th>
                {data.apis[0]?.daily.map((day) => <th key={day.date} className="text-right">{day.date.slice(5)}</th>)}
              </tr>
            </thead>
            <tbody>
              {data.apis.map((api) => {
                const state = limitState(api.month, api.monthlyLimit);
                return (
                  <tr key={api.id}>
                    <td className="whitespace-nowrap">
                      <span className="flex items-center gap-1.5 font-bold">{api.name}{api.blocked && <Badge tone="danger">차단 중</Badge>}</span>
                      <span className="block text-ink-faint">{api.purpose}</span>
                    </td>
                    <td className="text-right tabular-nums">{api.today.toLocaleString()}</td>
                    <td className="text-right font-bold tabular-nums">{api.month.toLocaleString()}</td>
                    <td className={cn("text-right tabular-nums", api.failedMonth > 0 && "text-danger")}>{api.failedMonth.toLocaleString()}</td>
                    <td className="min-w-32">
                      {state ? (
                        <>
                          <span className="block h-1.5 overflow-hidden rounded-full bg-fill">
                            <span className={cn("block h-full", BAR[state.level])} style={{ width: `${Math.min(100, state.percent)}%` }} />
                          </span>
                          <span className="text-[12px] text-ink-faint tabular-nums">{state.percent}% / {api.monthlyLimit?.toLocaleString()}</span>
                        </>
                      ) : <span className="text-ink-faint">정하지 않음</span>}
                      {api.blockOnLimit && !api.blocked && <span className="block text-[12px] text-ink-sub">초과 시 차단</span>}
                      {canEdit && (
                        <button type="button" className="mt-0.5 block text-[12px] text-primary-deep hover:underline" onClick={() => setEditing(api.id)}>
                          한도 {state ? "바꾸기" : "정하기"}
                        </button>
                      )}
                      {api.alerts.map((alert) => (
                        <span key={alert.percent} className="block text-[11px] text-ink-faint">
                          {alert.percent}% 알림 {new Date(alert.sentAt).toLocaleDateString("ko-KR", { timeZone: "Asia/Seoul" })} 보냄
                        </span>
                      ))}
                    </td>
                    {api.daily.map((day) => <td key={day.date} className="text-right tabular-nums">{day.count.toLocaleString()}</td>)}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      {canEdit && target && <LimitSheet api={target} onClose={() => setEditing(null)} />}
    </section>
  );
}
