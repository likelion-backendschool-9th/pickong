"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { BackendPending } from "../../_components/BackendPending";
import { isBackendMissing } from "../../_lib/backendMissing";
import { Donut, StackedArea, SWATCH } from "../../_components/charts";
import { ReportCard, ReportPage } from "../../_components/Report";
import { StatRow, StatTile } from "../../_components/StatTile";
import { Delta, PeriodTabs } from "../../_components/Usage";
import { foldSlices } from "../../_lib/charts";
import { useInflow } from "../_api/trafficApi";
import { foldSeries, formatPercent, percent, sourceLabel, verifyInflow } from "../_lib/traffic";

/** 색을 주는 출처 수. 나머지는 회색. 도넛, 면 그래프, 표가 같은 순서로 같은 색을 씀 */
const COLORED = 5;

export function InflowScreen() {
  const [days, setDays] = useState(30);
  const { data, isPending, isError, error, refetch, isPlaceholderData } = useInflow(days);
  const failures = data ? verifyInflow(data) : [];
  const ranked = data ? [...data.sources].sort((a, b) => b.visitors - a.visitors) : [];
  const top = ranked[0];
  const maxVisitors = Math.max(1, top?.visitors ?? 0);
  const slices = foldSlices(ranked.map((s) => ({ label: sourceLabel(s.source), value: s.visitors })), COLORED);
  // 가입 전환율이 가장 높은 출처. 방문자가 적으면 우연히 높게 나오므로 전체 방문자의 5% 이상인 출처만 봄
  const best = data
    ? ranked.filter((s) => s.visitors >= data.visitors * 0.05 && s.signups > 0).sort((a, b) => b.signups / b.visitors - a.signups / a.visitors)[0]
    : undefined;

  return (
    <ReportPage
      title="유입 분석"
      description={data ? `${data.from} ~ ${data.to}, 한국 시간. 방문자는 브라우저 기준이고 IP와 기기 정보는 저장하지 않아요.` : "어디서 들어오고, 그중 누가 가입하는지 봐요."}
      aside={<PeriodTabs value={days} onChange={setDays} />}
    >
      {isPending ? (
        <Skeleton className="h-96" />
      ) : isError ? (
        isBackendMissing(error) ? <BackendPending /> : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.visitors === 0 ? (
        <EmptyState title="이 기간에 방문 기록이 없어요" description="방문 기록은 사이트에 들어올 때부터 쌓여요. 더 긴 기간을 골라 보세요." />
      ) : (
        <div className={cn("space-y-4", isPlaceholderData && "opacity-50")} aria-busy={isPlaceholderData}>
          {failures.length > 0 && (
            <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">
              서버 숫자가 서로 맞지 않아요: {failures.join(", ")}. 개발팀에 알려 주세요.
            </p>
          )}
          <StatRow>
            <StatTile label="방문자" value={data.visitors.toLocaleString()} unit="명" delta={<Delta value={data.visitors} before={data.previousVisitors} />} note={`최근 ${data.days}일, 같은 사람은 한 번만`} />
            <StatTile label="신규 가입" value={data.signups.toLocaleString()} unit="명" delta={<Delta value={data.signups} before={data.previousSignups} />} note="기간 안에 가입한 회원" />
            <StatTile label="가입 전환율" value={String(percent(data.signups, data.visitors) ?? "-")} unit="%" note="신규 가입 ÷ 방문자" />
            <StatTile text label="가장 많이 들어온 곳" value={top ? sourceLabel(top.source) : "-"}
              note={top ? `방문자의 ${formatPercent(percent(top.visitors, data.visitors))}, ${top.visitors.toLocaleString()}명` : undefined} />
          </StatRow>
          {best && (
            <p className="rounded-lg bg-fill px-4 py-2.5 text-[13px] text-ink-sub">
              <b className="text-ink">{sourceLabel(best.source)}</b>에서 온 방문자의 {formatPercent(percent(best.signups, best.visitors))}가 가입했어요. 방문자가 충분한 출처 중 전환율이 가장 높아요.
            </p>
          )}

          <div className="grid gap-4 lg:grid-cols-5">
            <div className="lg:col-span-3">
              <ReportCard title="일별 방문자" note="출처별로 쌓아서, 그날 들어온 출처 기준">
                <div className="py-4">
                  <StackedArea dates={data.daily.map((d) => d.date)} series={foldSeries(data.daily, data.sources, COLORED)} unit="명" />
                </div>
              </ReportCard>
            </div>
            <div className="lg:col-span-2">
              <ReportCard title="출처 비중" note="기간 안에 처음 들어온 출처">
                <Donut stacked slices={slices} unit="명" totalLabel="방문자" />
              </ReportCard>
            </div>
          </div>

          <ReportCard title="출처별 유입" note="방문자 많은 순">
            <div className="admin-scroll">
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>출처</th>
                    <th className="w-[28%]">방문자</th>
                    <th className="text-right">비율</th>
                    <th className="text-right">앞 기간 대비</th>
                    <th className="text-right">가입</th>
                    <th className="text-right">가입 전환율</th>
                  </tr>
                </thead>
                <tbody>
                  {ranked.map((s, i) => (
                    <tr key={s.source ?? "direct"}>
                      <td className="max-w-[240px] font-medium">
                        <span className="flex items-center gap-2">
                          <span className={cn("size-2.5 shrink-0 rounded-sm", i < COLORED ? SWATCH[i] : "bg-chart-other")} aria-hidden />
                          <span className="truncate">{sourceLabel(s.source)}</span>
                        </span>
                      </td>
                      <td>
                        <div className="flex items-center gap-2">
                          <div className="h-1.5 flex-1 rounded-full bg-fill"><div className="h-full rounded-full bg-admin-gauge" style={{ width: `${(s.visitors / maxVisitors) * 100}%` }} /></div>
                          <span className="w-14 text-right tabular-nums">{s.visitors.toLocaleString()}</span>
                        </div>
                      </td>
                      <td className="text-right tabular-nums">{formatPercent(percent(s.visitors, data.visitors))}</td>
                      <td className="text-right"><Delta value={s.visitors} before={s.previousVisitors} /></td>
                      <td className="text-right tabular-nums">{s.signups.toLocaleString()}</td>
                      <td className="text-right tabular-nums">{formatPercent(percent(s.signups, s.visitors))}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <p className="border-t border-line px-5 py-3 text-[12px] leading-5 text-ink-faint">
              출처는 주소의 utm_source, 없으면 들어온 사이트 주소를 써요. 한 사람은 기간 안에 처음 들어온 출처 하나에만 세어서 표의 합이 위의 방문자와 같아요.
              가입은 가입한 회원의 첫 방문 출처를 따라요. 방문자가 적은 출처는 전환율이 크게 흔들려요.
            </p>
          </ReportCard>
        </div>
      )}
    </ReportPage>
  );
}
