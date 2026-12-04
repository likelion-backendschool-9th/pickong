"use client";

import { ChevronRight } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { usePlaceSubmissions } from "@/entities/place-submission";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { Skeleton } from "@/shared/ui/display";
import { useAdminStats, useAdminSummary, usePendingCreatorApplicationCount } from "./_api/adminApi";
import { DailyBars, Ring, SourceBars } from "./_components/Gauges";
import { VisitorChart } from "./_components/VisitorChart";
import { usePendingReportCount } from "./_lib/useAdminBadges";

/** 관리자 홈: 서비스 통계와 처리할 일. 메뉴는 왼쪽 패널(AdminShell) */
export function AdminDashboard({ unifiedSummary = true }: { unifiedSummary?: boolean }) {
  const { data } = useAdminSummary(unifiedSummary);
  const { data: stats, isError: statsFailed } = useAdminStats();
  const creatorCount = usePendingCreatorApplicationCount();
  const pendingReports = usePendingReportCount();
  const { data: submissions } = usePlaceSubmissions();
  const pendingSubmissions = submissions?.filter((item) => item.status === "PENDING").length;
  const summaryNote = unifiedSummary ? undefined : "미연동";
  const statsNote = statsFailed ? "확인 불가" : undefined;

  const pendingCreatorApplications = creatorCount.isSuccess ? creatorCount.data.pendingCreatorApplications : undefined;

  const todo = unifiedSummary && data && pendingCreatorApplications !== undefined
    ? data.pendingReports + pendingCreatorApplications + data.pendingRefunds + data.scheduledSettlements
    : null;
  const summary = summarize(stats?.dailyVisitors);

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <header className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">대시보드</h1>
        <p className="text-[13px] text-ink-faint tabular-nums">{stats?.dailyVisitors.at(-1)?.date} 기준 (한국 시간)</p>
      </header>
      {statsFailed && <p className="mt-3 rounded-md border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">통계를 불러오지 못했어요.</p>}

      <dl className="mt-6 grid grid-cols-2 divide-line overflow-hidden rounded-lg border border-line bg-bg max-lg:divide-y lg:grid-cols-4 lg:divide-x">
        <Stat label="오늘 방문자" value={stats?.todayVisitors} unit="명" note={statsNote} hint={compareYesterday(stats?.dailyVisitors)} />
        <Stat label="전체 회원" value={stats?.totalUsers} unit="명" note={statsNote} hint="탈퇴 완료 제외" />
        <Stat label="전체 게시물" value={stats?.totalFeeds} unit="개" note={statsNote} hint="삭제 제외" />
        <Stat label="전체 장소" value={stats?.totalPlaces} unit="곳" note={statsNote} hint="삭제 제외" />
      </dl>

      <div className="mt-6 grid divide-line overflow-hidden rounded-lg border border-line bg-bg max-xl:divide-y sm:grid-cols-2 xl:grid-cols-4 xl:divide-x">
        <Ring label="최근 7일 활성 회원" part={stats?.activeUsers7d} whole={stats?.totalUsers} unit="명" />
        <Ring label="오늘 방문 중 회원" part={stats?.todayMemberVisitors} whole={stats?.todayVisitors} unit="명" />
        <Ring label="전체 공개 게시물" part={stats?.publicFeeds} whole={stats?.totalFeeds} unit="개" />
        <Ring label="장소 태그 게시물" part={stats?.feedsWithPlace} whole={stats?.totalFeeds} unit="개" />
      </div>

      <div className="mt-6 grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_340px]">
        <div className="space-y-6">
          <Card title="방문자" aside="최근 14일">
            <div className="px-5 pt-4 pb-5">
              <dl className="mb-4 flex gap-10">
                <Mini label="합계 (일별 합)" value={summary?.total} />
                <Mini label="하루 평균" value={summary?.average} />
                <Mini label="최고" value={summary?.peak} />
              </dl>
              {stats ? (
                <VisitorChart days={stats.dailyVisitors} />
              ) : statsFailed ? (
                <p className="flex h-[220px] items-center justify-center text-[13px] text-ink-faint">확인 불가</p>
              ) : (
                <Skeleton className="h-[220px]" />
              )}
            </div>
          </Card>

          <div className="grid gap-6 md:grid-cols-2">
            <Card title="신규 가입" aside="최근 14일">
              <div className="px-5 py-4">
                <DailyBars days={stats?.dailySignups} unit="명" />
              </div>
            </Card>
            <Card title="새 게시물" aside="최근 14일">
              <div className="px-5 py-4">
                <DailyBars days={stats?.dailyFeeds} unit="개" />
              </div>
            </Card>
          </div>

          <Card title="일별 기록" aside="최근 7일">
            <table className="w-full text-[13px] tabular-nums">
              <thead>
                <tr className="border-b border-line text-left text-[12px] text-ink-faint">
                  <th className="px-5 py-2 font-medium">날짜</th>
                  <th className="px-5 py-2 text-right font-medium">방문자</th>
                  <th className="px-5 py-2 text-right font-medium">전날 대비</th>
                </tr>
              </thead>
              <tbody>
                {dailyRows(stats?.dailyVisitors).map((row) => (
                  <tr key={row.date} className="border-b border-line last:border-0 hover:bg-fill">
                    <td className="px-5 py-2.5">{row.date}</td>
                    <td className="px-5 py-2.5 text-right font-medium">{row.count.toLocaleString()}</td>
                    <td className="px-5 py-2.5 text-right text-ink-sub">{signed(row.diff)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
        </div>

        <div className="space-y-6">
        <Card title="처리할 일" aside={unifiedSummary && todo !== null ? `${todo}건` : undefined}>
          {!unifiedSummary && (
            <p className="border-b border-line bg-fill px-5 py-2.5 text-[12px] leading-relaxed text-ink-sub">크리에이터 심사 건수만 실제 대기 수예요. 환불·정산은 아직 연결되지 않아 합계를 만들지 않아요.</p>
          )}
          {unifiedSummary && creatorCount.isError && (
            <p className="border-b border-line px-5 py-2.5 text-[12px] text-ink-sub">크리에이터 대기 건수를 확인하지 못했어요.</p>
          )}
          <ul>
            <Todo href={routes.adminReports()} label="신고" count={pendingReports} />
            <Todo href={routes.adminPlaceSubmissions()} label="장소 제보" count={pendingSubmissions} />
            <Todo
              href={routes.adminCreators()}
              label="크리에이터 심사"
              count={creatorCount.isSuccess ? pendingCreatorApplications : undefined}
              countNote={creatorCount.isError ? "확인 불가" : undefined}
            />
            <Todo href={routes.adminRefunds()} label="환불" count={data?.pendingRefunds} countNote={summaryNote} />
            <Todo href={routes.adminSettlements()} label="정산" count={data?.scheduledSettlements} countLabel="지급 예정" countNote={summaryNote} />
            <Todo href={routes.adminUsers()} label="제재 중인 사용자" count={data?.sanctionedUsers} countLabel="제재 중" countNote={summaryNote} />
            <Todo href={routes.adminContents()} label="숨긴 콘텐츠" count={data?.hiddenContents} countLabel="숨김" countNote={summaryNote} />
          </ul>
        </Card>
        <Card title="유입 경로" aside="최근 14일">
          <SourceBars sources={stats?.sources} />
        </Card>
        </div>
      </div>
    </div>
  );
}

function Card({ title, aside, children }: { title: string; aside?: string; children: ReactNode }) {
  return (
    <section className="overflow-hidden rounded-lg border border-line bg-bg">
      <div className="flex items-center justify-between border-b border-line px-5 py-3">
        <h2 className="text-[14px] font-bold">{title}</h2>
        {aside && <span className="text-[12px] text-ink-faint tabular-nums">{aside}</span>}
      </div>
      {children}
    </section>
  );
}

function Stat({ label, value, unit, note, hint }: { label: string; value?: number; unit: string; note?: string; hint?: string }) {
  return (
    <div className="px-5 py-4">
      <dt className="text-[13px] text-ink-sub">{label}</dt>
      <dd className="mt-1 text-[28px] leading-9 font-bold tracking-[-0.5px] tabular-nums">
        {value !== undefined ? (
          <>
            {value.toLocaleString()}
            <span className="ml-0.5 text-[14px] font-medium text-ink-faint">{unit}</span>
          </>
        ) : (
          <span className="text-[14px] font-normal text-ink-faint">{note ?? "불러오는 중"}</span>
        )}
      </dd>
      <dd className="mt-0.5 h-4 text-[12px] text-ink-faint tabular-nums">{hint}</dd>
    </div>
  );
}

function Mini({ label, value }: { label: string; value?: number }) {
  return (
    <div>
      <dt className="text-[12px] text-ink-faint">{label}</dt>
      <dd className="text-[18px] font-bold tabular-nums">{value?.toLocaleString() ?? "-"}</dd>
    </div>
  );
}

type Days = { date: string; count: number }[] | undefined;

const signed = (value: number | null) => (value === null ? "-" : `${value > 0 ? "+" : ""}${value.toLocaleString()}`);

/** 마지막 이틀의 차이. 기록이 이틀보다 적으면 표시하지 않음 */
function compareYesterday(days: Days) {
  if (!days || days.length < 2) return undefined;
  return `전날보다 ${signed(days[days.length - 1].count - days[days.length - 2].count)}명`;
}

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

function Todo({ href, label, count, countLabel = "대기", countNote }: { href: string; label: string; count?: number; countLabel?: string; countNote?: string }) {
  return (
    <li className="border-b border-line last:border-0">
      <Link href={href} className="flex items-center gap-3 px-5 py-3 text-[13px] hover:bg-fill">
        <span className="min-w-0 flex-1 truncate">{label}</span>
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
