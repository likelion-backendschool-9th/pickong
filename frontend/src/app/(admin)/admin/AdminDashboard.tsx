"use client";

import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { useState, type ReactNode } from "react";
import { usePlaceSubmissions } from "@/entities/place-submission";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Skeleton } from "@/shared/ui/display";
import { useAdminStats, useAdminSummary, usePendingCreatorApplicationCount } from "./_api/adminApi";
import { useContentPerformance, useUsageTrend, type UsageMetric } from "./_api/operationsApi";
import { ApiCallsSummary } from "./_components/ApiCallsSummary";
import { RecentActivity } from "./_components/Activity";
import { Ring, SourceBars } from "./_components/Gauges";
import { Heatmap } from "./_components/Heatmap";
import { TopFeeds, TopPlaces } from "./_components/Ranking";
import { RegionMap } from "./_components/RegionMap";
import { TrendChart } from "./_components/TrendChart";
import { Activation, AiCost, Delta, MetricTab, PeriodTabs, previousTotal, series, Sparkline, total, waitingDays } from "./_components/Usage";
import { usePendingReportCount } from "./_lib/useAdminBadges";

const REACTIONS: UsageMetric[] = ["likes", "comments", "feedBookmarks", "placeSaves"];

/** 위에서 고르는 핵심 지표. keys를 더한 값이 그 지표 */
const METRICS: { id: string; label: string; unit: string; keys: UsageMetric[] }[] = [
  { id: "visitors", label: "방문자", unit: "명", keys: ["visitors"] },
  { id: "signups", label: "신규 가입", unit: "명", keys: ["signups"] },
  { id: "feeds", label: "새 게시물", unit: "개", keys: ["feeds"] },
  { id: "reactions", label: "반응", unit: "건", keys: REACTIONS },
];

const REACTION_ITEMS: { key: UsageMetric; label: string; unit: string }[] = [
  { key: "likes", label: "좋아요", unit: "건" },
  { key: "comments", label: "댓글", unit: "개" },
  { key: "feedBookmarks", label: "게시물 저장", unit: "건" },
  { key: "placeSaves", label: "장소 저장", unit: "곳" },
];

/** 관리자 홈: 서비스 통계와 처리할 일. 메뉴는 왼쪽 패널(AdminShell) */
export function AdminDashboard({ unifiedSummary = true }: { unifiedSummary?: boolean }) {
  const [days, setDays] = useState(30);
  const [metricId, setMetricId] = useState("visitors");
  const { data: usage, isError: usageFailed } = useUsageTrend(days);
  const { data: ranking, isError: rankingFailed } = useContentPerformance();
  const { data } = useAdminSummary(unifiedSummary);
  const { data: stats, isError: statsFailed } = useAdminStats();
  const creatorCount = usePendingCreatorApplicationCount();
  const pendingReports = usePendingReportCount();
  const { data: submissions } = usePlaceSubmissions();
  const pendingSubmissions = submissions?.filter((item) => item.status === "PENDING").length;
  const summaryNote = unifiedSummary ? undefined : "미연동";

  const pendingCreatorApplications = creatorCount.isSuccess ? creatorCount.data.pendingCreatorApplications : undefined;

  const todo = unifiedSummary && data && pendingCreatorApplications !== undefined
    ? data.pendingReports + pendingCreatorApplications + data.pendingRefunds + data.scheduledSettlements
    : null;
  const metric = METRICS.find((m) => m.id === metricId) ?? METRICS[0];
  const trend = usage?.daily.map((d) => ({ date: d.date, count: metric.keys.reduce((sum, key) => sum + d[key], 0) }));
  const summary = summarize(trend);
  const period = `최근 ${days}일`;

  return (
    <div className="min-h-dvh bg-admin-backdrop">
      <div className="mx-auto max-w-[1640px] px-8 py-8">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="text-[24px] leading-8 font-bold tracking-[-0.5px]">대시보드</h1>
            <p className="mt-0.5 text-[13px] text-ink-faint tabular-nums">{stats?.dailyVisitors.at(-1)?.date} 기준 (한국 시간)</p>
          </div>
          <PeriodTabs value={days} onChange={setDays} />
        </div>
        {statsFailed && <p className="mt-3 rounded-lg border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">통계를 불러오지 못했어요.</p>}
        {usageFailed && <p className="mt-3 rounded-lg border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">기간 통계를 불러오지 못했어요.</p>}

        <dl className="mt-5 flex flex-wrap gap-x-8 gap-y-2 text-[13px]">
          <Fact label="오늘 방문" value={stats?.todayVisitors} unit="명" />
          <Fact label="전체 회원" value={stats?.totalUsers} unit="명" />
          <Fact label="전체 게시물" value={stats?.totalFeeds} unit="개" />
          <Fact label="전체 장소" value={stats?.totalPlaces} unit="곳" />
        </dl>

        <section className="mt-3 overflow-hidden rounded-xl border border-line bg-bg shadow-sm">
          <div className="grid grid-cols-2 divide-x divide-line border-b border-line lg:grid-cols-4">
            {METRICS.map((m) => (
              <MetricTab key={m.id} label={m.label} unit={m.unit} selected={m.id === metric.id} onSelect={() => setMetricId(m.id)}
                value={total(usage, m.keys)} before={previousTotal(usage, m.keys)} />
            ))}
          </div>
          <div className="px-5 pt-4 pb-3">
            <p className="mb-2 text-[12px] text-ink-faint tabular-nums">
              {period} 일별 {metric.label}
              {summary && ` · 하루 평균 ${summary.average.toLocaleString()}${metric.unit} · 최고 ${summary.peak.toLocaleString()}${metric.unit}`}
            </p>
            {trend ? (
              <TrendChart days={trend} label={metric.label} unit={metric.unit} />
            ) : usageFailed ? (
              <p className="flex h-[260px] items-center justify-center text-[13px] text-ink-faint">확인 불가</p>
            ) : (
              <Skeleton className="h-[260px]" />
            )}
          </div>
        </section>

        <div className="mt-5 grid items-start gap-5 xl:grid-cols-[minmax(0,1fr)_360px]">
          <div className="space-y-5">
            <Card title="반응" aside={period}>
              <div className="grid grid-cols-2 gap-px bg-line pt-px md:grid-cols-4">
                {REACTION_ITEMS.map(({ key, label, unit }) => (
                  <div key={key} className="bg-bg px-5 pt-3 pb-2">
                    <p className="text-[12px] text-ink-sub">{label}</p>
                    <p className="mt-1 text-[20px] font-bold tabular-nums">
                      {total(usage, [key])?.toLocaleString() ?? "-"}
                      <span className="ml-0.5 text-[12px] font-medium text-ink-faint">{unit}</span>
                    </p>
                    <div className="h-5"><Delta value={total(usage, [key])} before={previousTotal(usage, [key])} /></div>
                    <Sparkline days={series(usage, key)} />
                  </div>
                ))}
              </div>
              <p className="border-t border-line px-5 py-2.5 text-[12px] text-ink-faint">지금 남아 있는 기록 기준이에요. 취소한 좋아요와 저장, 삭제한 댓글은 빠져요.</p>
            </Card>

            <Card title="지역별 현황" aside="전체 기간">
              <RegionMap />
            </Card>

            <Card title="활동 시간대" aside={period}>
              <Heatmap days={days} />
            </Card>

            <div className="grid items-start gap-5 lg:grid-cols-2">
              <Card title="인기 게시물" aside="전체 기간">
                <TopFeeds feeds={ranking?.feeds} failed={rankingFailed} />
              </Card>
              <Card title="많이 저장한 장소" aside="전체 기간">
                <TopPlaces places={ranking?.places} failed={rankingFailed} />
              </Card>
            </div>

            <Card title="서비스 비율">
              <div className="grid border-t border-line sm:grid-cols-2 sm:divide-x sm:divide-line">
                <Ring label="최근 7일 활성 회원" part={stats?.activeUsers7d} whole={stats?.totalUsers} unit="명" />
                <Ring label="오늘 방문 중 회원" part={stats?.todayMemberVisitors} whole={stats?.todayVisitors} unit="명" />
                <Ring label="전체 공개 게시물" part={stats?.publicFeeds} whole={stats?.totalFeeds} unit="개" />
                <Ring label="장소 태그 게시물" part={stats?.feedsWithPlace} whole={stats?.totalFeeds} unit="개" />
              </div>
            </Card>

            <div className="grid items-start gap-5 md:grid-cols-2">
              <Card title="가입 후 이용" aside={period}>
                <Activation data={usage?.activation} />
              </Card>
              <Card title="유입 경로" aside="최근 14일">
                <SourceBars sources={stats?.sources} />
              </Card>
            </div>
          </div>

          <div className="space-y-5">
        <Card title="처리할 일" aside={unifiedSummary && todo !== null ? `${todo}건` : undefined}>
          {!unifiedSummary && (
            <p className="border-b border-line bg-fill px-5 py-2.5 text-[12px] leading-relaxed text-ink-sub">크리에이터 심사 건수만 실제 대기 수예요. 환불·정산은 아직 연결되지 않아 합계를 만들지 않아요.</p>
          )}
          {unifiedSummary && creatorCount.isError && (
            <p className="border-b border-line px-5 py-2.5 text-[12px] text-ink-sub">크리에이터 대기 건수를 확인하지 못했어요.</p>
          )}
          <ul>
            <Todo href={routes.adminReports()} label="신고" count={pendingReports} waited={waitingDays(usage?.waiting.oldestReportAt)} />
            <Todo href={routes.adminPlaceSubmissions()} label="장소 제보" count={pendingSubmissions} waited={waitingDays(usage?.waiting.oldestSubmissionAt)} />
            <Todo
              href={routes.adminCreators()}
              label="크리에이터 심사"
              count={creatorCount.isSuccess ? pendingCreatorApplications : undefined}
              countNote={creatorCount.isError ? "확인 불가" : undefined}
            />
            <Todo href={routes.adminRefunds()} label="환불" count={data?.pendingRefunds} countNote={summaryNote} />
            <Todo href={routes.adminSettlements()} label="정산" count={data?.scheduledSettlements} countLabel="지급 대상" countNote={summaryNote} />
            <Todo href={routes.adminUsers()} label="제재 중인 사용자" count={data?.sanctionedUsers} countLabel="제재 중" countNote={summaryNote} />
            <Todo href={routes.adminContents()} label="숨긴 콘텐츠" count={data?.hiddenContents} countLabel="숨김" countNote={summaryNote} />
          </ul>
        </Card>
            <Card title="최근 활동" aside="1분마다 갱신">
              <RecentActivity />
            </Card>
            <Card title="AI 장소 추출" aside={period}>
              <AiCost data={usage?.ai} />
            </Card>
            <Card title="유료 API 호출">
              <ApiCallsSummary />
            </Card>
            <Card title="일별 방문자" aside="최근 7일">
              <table className="w-full text-[13px] tabular-nums">
                <tbody>
                  {dailyRows(stats?.dailyVisitors).map((row) => (
                    <tr key={row.date} className="border-t border-line hover:bg-fill">
                      <td className="px-5 py-2.5 text-ink-sub">{row.date.slice(5)}</td>
                      <td className="px-5 py-2.5 text-right font-medium">{row.count.toLocaleString()}명</td>
                      <td className="w-20 px-5 py-2.5 text-right text-ink-faint">{signed(row.diff)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </Card>
          </div>
        </div>
      </div>
    </div>
  );
}

function Fact({ label, value, unit }: { label: string; value?: number; unit: string }) {
  return (
    <div className="flex items-baseline gap-1.5">
      <dt className="text-ink-faint">{label}</dt>
      <dd className="font-bold tabular-nums">{value === undefined ? "-" : `${value.toLocaleString()}${unit}`}</dd>
    </div>
  );
}

function Card({ title, aside, children }: { title: string; aside?: string; children: ReactNode }) {
  return (
    <section className="overflow-hidden rounded-xl border border-line bg-bg shadow-sm">
      <div className="flex items-center justify-between px-5 pt-4 pb-3">
        <h2 className="text-[15px] font-bold">{title}</h2>
        {aside && <span className="text-[12px] text-ink-faint tabular-nums">{aside}</span>}
      </div>
      {children}
    </section>
  );
}

type Days = { date: string; count: number }[] | undefined;

const signed = (value: number | null) => (value === null ? "-" : `${value > 0 ? "+" : ""}${value.toLocaleString()}`);

function summarize(days: Days) {
  if (!days || days.length === 0) return undefined;
  const total = days.reduce((sum, d) => sum + d.count, 0);
  return { total, average: Math.round(total / days.length), peak: Math.max(...days.map((d) => d.count)) };
}

/** 최근 7일, 최신 날짜부터 */
function dailyRows(days: Days) {
  return (days ?? [])
    .map((d, i, all) => ({ ...d, diff: i === 0 ? null : d.count - all[i - 1].count }))
    .slice(-7)
    .reverse();
}

function Todo({ href, label, count, countLabel = "대기", countNote, waited }: { href: string; label: string; count?: number; countLabel?: string; countNote?: string; waited?: number | null }) {
  return (
    <li className="border-b border-line last:border-0">
      <Link href={href} className="flex items-center gap-3 px-5 py-3 text-[13px] hover:bg-fill">
        <span className="min-w-0 flex-1 truncate">
          {label}
          {waited !== undefined && waited !== null && <span className="ml-2 text-[12px] text-ink-faint">{waited === 0 ? "오늘 접수" : `가장 오래 ${waited}일`}</span>}
        </span>
        {countNote ? (
          <span className="text-[12px] text-ink-faint">{countNote}</span>
        ) : count !== undefined && count > 0 ? (
          <span className={cn("text-[13px] font-bold tabular-nums", countLabel === "대기" ? "text-danger" : "text-ink")}>
            <span className="mr-1 text-[12px] font-normal text-ink-faint">{countLabel}</span> {count}
          </span>
        ) : (
          <span className="text-[13px] text-ink-faint">-</span>
        )}
        <ChevronRight size={14} className="text-ink-faint" />
      </Link>
    </li>
  );
}
