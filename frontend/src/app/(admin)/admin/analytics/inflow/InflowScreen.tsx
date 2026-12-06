"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { Delta, PeriodTabs } from "../../_components/Usage";
import { ReportCard, ReportPage } from "../../_components/Report";
import { TrendChart } from "../../_components/TrendChart";
import { useInflow } from "../_api/trafficApi";
import { StatRow, StatTile } from "../_components/StatTile";
import { dailySeries, formatPercent, percent, sourceLabel, verifyInflow } from "../_lib/traffic";

const FIELD = "h-9 rounded-md border border-line bg-bg px-3 text-[13px]";

export function InflowScreen() {
  const [days, setDays] = useState(30);
  // undefined 는 전체, 빈 문자열은 직접 방문
  const [picked, setPicked] = useState<string | undefined>(undefined);
  const { data, isPending, isError, error, refetch, isPlaceholderData } = useInflow(days);
  const failures = data ? verifyInflow(data) : [];
  const top = data?.sources.reduce((a, b) => (b.visitors > a.visitors ? b : a), data.sources[0]);
  const maxVisitors = Math.max(1, ...(data?.sources.map((s) => s.visitors) ?? [0]));
  // 기간을 바꿔 선택한 출처가 사라지면 전체로 돌아감
  const selected = data && picked !== undefined && data.sources.some((s) => (s.source ?? "") === picked) ? picked : undefined;

  return (
    <ReportPage
      title="유입 분석"
      description={data ? `${data.from} ~ ${data.to}, 한국 시간. 방문자는 브라우저 기준이고 IP와 기기 정보는 저장하지 않아요.` : "어디서 들어오고, 그중 누가 가입하는지 봐요."}
      aside={<PeriodTabs value={days} onChange={setDays} />}
    >
      {isPending ? (
        <Skeleton className="h-96" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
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
            <StatTile label="가입 전환율" value={formatPercent(percent(data.signups, data.visitors)).replace("%", "")} unit="%" note="신규 가입 ÷ 방문자" />
            <StatTile text label="가장 많이 들어온 곳" value={top ? sourceLabel(top.source) : "-"}
              note={top ? `방문자의 ${formatPercent(percent(top.visitors, data.visitors))}, ${top.visitors.toLocaleString()}명` : undefined} />
          </StatRow>

          <ReportCard title="일별 방문자" note={selected === undefined ? "전체" : sourceLabel(selected || null)}>
            <div className="flex flex-wrap items-center gap-2 border-b border-line px-5 py-3">
              <label htmlFor="inflow-source" className="text-[13px] text-ink-sub">출처</label>
              <select id="inflow-source" className={FIELD} value={selected ?? "__all"} onChange={(e) => setPicked(e.target.value === "__all" ? undefined : e.target.value)}>
                <option value="__all">전체</option>
                {data.sources.map((s) => <option key={s.source ?? "direct"} value={s.source ?? ""}>{sourceLabel(s.source)}</option>)}
              </select>
              <span className="text-[12px] text-ink-faint">아래 표에서 줄을 눌러도 바뀌어요</span>
            </div>
            <div className="px-3 py-4">
              <TrendChart days={dailySeries(data.daily, selected)} label="방문자" unit="명" />
            </div>
          </ReportCard>

          <ReportCard title="출처별 유입" note="기간 안에 처음 들어온 출처 기준">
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
                  {data.sources.map((s) => {
                    const key = s.source ?? "";
                    const on = selected === key;
                    return (
                      <tr key={key || "direct"} className={cn("cursor-pointer hover:bg-fill", on && "bg-fill")} onClick={() => setPicked(on ? undefined : key)}>
                        <td className="max-w-[240px] truncate font-medium">
                          <button type="button" aria-pressed={on} className="max-w-full truncate text-left" onClick={(e) => { e.stopPropagation(); setPicked(on ? undefined : key); }}>
                            {sourceLabel(s.source)}
                          </button>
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
                    );
                  })}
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
