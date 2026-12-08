"use client";

import Link from "next/link";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { useWithdrawalStats } from "../../_api/operationsApi";
import { BackendPending } from "../../_components/BackendPending";
import { Columns, Donut, StackedArea, SWATCH } from "../../_components/charts";
import { ReportCard, ReportPage } from "../../_components/Report";
import { StatRow, StatTile } from "../../_components/StatTile";
import { Delta, PeriodTabs } from "../../_components/Usage";
import { isBackendMissing } from "../../_lib/backendMissing";
import { foldSlices, percentOf } from "../../_lib/charts";
import { WITHDRAWAL_REASONS } from "../../_lib/withdrawalReasons";
import { useVoc } from "../_api/vocApi";
import { formatPercent } from "../_lib/traffic";
import { cancelRate, formatMinutes, heatmapLevels, perMember, rankedTypes, repeatRate, resolveRate, STALE_DAYS, summarize, typeLabel, typeResolveRate, typeSeries, verifyVoc, waitingDays, WEEKDAYS } from "../_lib/voc";

/** 색을 주는 유형 수. 유형이 5개라 모두 색을 가짐 */
const COLORED = 5;

export function VocScreen() {
  const [days, setDays] = useState(30);
  const { data, isPending, isError, error, refetch, isPlaceholderData } = useVoc(days);
  const failures = data ? verifyVoc(data) : [];
  const types = data ? rankedTypes(data.byType) : [];
  const summary = data ? summarize(data) : [];
  const slices = foldSlices(types.map((t) => ({ label: typeLabel(t.type), value: t.count })), COLORED);
  const rate = data ? resolveRate(data.status) : null;
  const waited = data ? waitingDays(data.oldestPendingAt, data.generatedAt) : 0;
  const admins = data ? [...data.byAdmin].sort((a, b) => b.resolved - a.resolved) : [];
  const maxResolved = Math.max(1, admins[0]?.resolved ?? 0);
  const levels = data ? heatmapLevels(data.heatmap) : [];
  const heatColors = ["bg-fill", "bg-primary/20", "bg-primary/40", "bg-primary/65", "bg-primary"];

  return (
    <ReportPage
      title="VOC 분석"
      description={data ? `${data.from} ~ ${data.to}, 한국 시간. 접수한 날 기준이고 문의 내용은 집계에 쓰지 않아요.` : "회원이 어떤 문제를 겪고, 얼마나 빨리 해결되는지 봐요."}
      aside={<PeriodTabs value={days} onChange={setDays} />}
    >
      {isPending ? (
        <Skeleton className="h-96" />
      ) : isError ? (
        isBackendMissing(error) ? <BackendPending /> : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <div className={cn("space-y-4", isPlaceholderData && "opacity-50")} aria-busy={isPlaceholderData}>
          {failures.length > 0 && (
            <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">
              서버 숫자가 서로 맞지 않아요: {failures.join(", ")}. 개발팀에 알려 주세요.
            </p>
          )}
          <StatRow>
            <StatTile label="접수" value={data.total.toLocaleString()} unit="건" delta={<Delta value={data.total} before={data.previousTotal} goodWhenDown />}
              note={data.status.cancelled > 0 ? `취소 ${data.status.cancelled.toLocaleString()}건 포함` : "취소 없음"} />
            <StatTile label="처리율" value={String(rate ?? "-")} unit="%" note="처리 완료 ÷ (접수 - 취소)" />
            <StatTile label="평균 처리 시간" value={formatMinutes(data.avgResolveMinutes)} note="접수부터 처리 완료까지" text />
            <StatTile label="접수 중" value={data.status.pending.toLocaleString()} unit="건"
              note={data.staleCount > 0 ? `${STALE_DAYS}일 넘게 밀린 문의 ${data.staleCount.toLocaleString()}건` : "밀린 문의 없음"} />
          </StatRow>

          {data.staleCount > 0 && (
            <p className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">
              <span>{STALE_DAYS}일 넘게 처리되지 않은 문의가 {data.staleCount.toLocaleString()}건 있어요. 가장 오래된 문의는 {waited}일째 기다리고 있어요.</span>
              <Link href={routes.adminInquiries()} className="font-bold underline">문의 처리 열기</Link>
            </p>
          )}

          {data.total === 0 ? (
            <>
              <EmptyState title="이 기간에 접수된 문의가 없어요" description="더 긴 기간을 골라 보세요." />
              <div className="grid gap-4 lg:grid-cols-2">
                <ReportCard title="처리 시간 분포"><EmptyState title="처리 완료된 문의가 아직 없어요" /></ReportCard>
                <ReportCard title="요일 · 시간대"><EmptyState title="접수된 문의가 아직 없어요" /></ReportCard>
              </div>
            </>
          ) : (
            <>
              {summary.length > 0 && (
                <ReportCard title="한눈에 보기" note="이 기간 데이터로 자동으로 만든 문장">
                  <ul className="space-y-2 px-5 py-4 text-[13px] leading-6 text-ink">
                    {summary.map((line) => (
                      <li key={line} className="flex gap-2"><span aria-hidden className="mt-2 size-1.5 shrink-0 rounded-full bg-primary" /><span>{line}</span></li>
                    ))}
                  </ul>
                </ReportCard>
              )}
              <div className="grid gap-4 lg:grid-cols-5">
                <div className="lg:col-span-3">
                  <ReportCard title="일별 접수" note="유형별로 쌓아서, 접수한 날 기준">
                    <div className="py-4">
                      <StackedArea dates={data.daily.map((d) => d.date)} series={typeSeries(data.daily, data.byType, COLORED)} unit="건" />
                    </div>
                  </ReportCard>
                </div>
                <div className="lg:col-span-2">
                  <ReportCard title="유형 비중" note="취소한 문의 포함">
                    <Donut stacked slices={slices} unit="건" totalLabel="접수" />
                  </ReportCard>
                </div>
              </div>

              <div className="grid gap-4 lg:grid-cols-2">
                <ReportCard title="처리 시간 분포" note="이 기간에 접수되어 처리 완료된 문의">
                  {data.status.resolved === 0 ? <EmptyState title="처리 완료된 문의가 아직 없어요" /> : (
                    <Columns items={[
                      { label: "1시간 이내", value: data.resolveTimes.within1h },
                      { label: "24시간 이내", value: data.resolveTimes.within1d },
                      { label: "3일 이내", value: data.resolveTimes.within3d },
                      { label: "3일 초과", value: data.resolveTimes.over3d },
                    ]} unit="건" />
                  )}
                </ReportCard>
                <ReportCard title="요일 · 시간대" note="접수한 시각, 한국 시간. 취소 포함">
                  <div className="overflow-x-auto px-5 py-4">
                    <div className="min-w-[620px] space-y-1" aria-label="요일별 시간대 문의 수">
                      <div className="grid grid-cols-[24px_repeat(24,minmax(0,1fr))] gap-1 text-center text-[10px] text-ink-faint">
                        <span />{Array.from({ length: 24 }, (_, hour) => <span key={hour}>{hour}</span>)}
                      </div>
                      {data.heatmap.map((row, day) => (
                        <div key={day} className="grid grid-cols-[24px_repeat(24,minmax(0,1fr))] gap-1">
                          <span className="text-xs text-ink-sub">{WEEKDAYS[day]}</span>
                          {row.map((count, hour) => <span key={hour} title={`${WEEKDAYS[day]}요일 ${hour}시, ${count}건`}
                            className={cn("aspect-square rounded-sm", heatColors[levels[day][hour]])} />)}
                        </div>
                      ))}
                      <div className="flex items-center justify-end gap-1 pt-2 text-xs text-ink-faint">
                        <span>적음</span>{heatColors.map((color, i) => <span key={i} className={cn("size-3 rounded-sm", color)} />)}<span>많음</span>
                      </div>
                    </div>
                  </div>
                </ReportCard>
              </div>

              <ReportCard title="유형별 상세" note="유형마다 얼마나 늘고, 얼마나 처리됐는지. 많은 순">
                <div className="admin-scroll">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>유형</th>
                        <th className="text-right">접수</th>
                        <th className="text-right">앞 기간 대비</th>
                        <th className="text-right">처리 완료</th>
                        <th className="text-right">접수 중</th>
                        <th className="text-right">취소</th>
                        <th className="text-right">처리율</th>
                        <th className="text-right">평균 처리 시간</th>
                      </tr>
                    </thead>
                    <tbody>
                      {types.map((t, i) => (
                        <tr key={t.type}>
                          <td className="font-medium">
                            <span className="flex items-center gap-2">
                              <span className={cn("size-2.5 shrink-0 rounded-sm", i < COLORED ? SWATCH[i] : "bg-chart-other")} aria-hidden />
                              {typeLabel(t.type)}
                            </span>
                          </td>
                          <td className="text-right tabular-nums">{t.count.toLocaleString()}</td>
                          <td className="text-right"><Delta value={t.count} before={t.previousCount} goodWhenDown /></td>
                          <td className="text-right tabular-nums">{t.resolved.toLocaleString()}</td>
                          <td className="text-right tabular-nums">{t.pending.toLocaleString()}</td>
                          <td className="text-right tabular-nums">{t.cancelled.toLocaleString()}</td>
                          <td className="text-right tabular-nums">{formatPercent(typeResolveRate(t))}</td>
                          <td className="text-right tabular-nums">{formatMinutes(t.avgResolveMinutes)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <p className="border-t border-line px-5 py-3 text-[12px] leading-5 text-ink-faint">
                  처리율은 처리 완료 ÷ (접수 - 취소)이고, 접수 중은 이 기간에 접수된 문의 중 아직 처리되지 않은 건수예요. 접수가 적은 유형은 숫자가 크게 흔들려요.
                </p>
              </ReportCard>

              <ReportCard title="처리한 관리자" note="이 기간에 접수되어 처리 완료된 문의, 많은 순">
                {admins.length === 0 ? (
                  <EmptyState title="처리 완료된 문의가 아직 없어요" />
                ) : (
                  <div className="admin-scroll">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>관리자</th>
                          <th className="w-[55%]">처리</th>
                          <th className="text-right">비율</th>
                        </tr>
                      </thead>
                      <tbody>
                        {admins.map((a, i) => (
                          <tr key={a.adminName ?? `unknown-${i}`}>
                            <td className="font-medium">{a.adminName ?? "알 수 없음"}</td>
                            <td>
                              <div className="flex items-center gap-2">
                                <div className="h-1.5 flex-1 rounded-full bg-fill"><div className="h-full rounded-full bg-admin-gauge" style={{ width: `${(a.resolved / maxResolved) * 100}%` }} /></div>
                                <span className="w-12 text-right tabular-nums">{a.resolved.toLocaleString()}</span>
                              </div>
                            </td>
                            <td className="text-right tabular-nums">{formatPercent(percentOf(a.resolved, data.status.resolved))}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </ReportCard>

              <h2 className="px-1 pt-2 text-[13px] font-bold text-ink-sub">문의한 회원</h2>
              <StatRow>
                <StatTile label="문의한 회원" value={data.members.inquirers.toLocaleString()} unit="명" note="이 기간에 한 번이라도 문의한 회원" />
                <StatTile label="다시 문의한 회원" value={data.members.repeat.toLocaleString()} unit="명" note={`두 번 이상 문의, 문의한 회원의 ${formatPercent(repeatRate(data.members))}`} />
                <StatTile label="회원 한 명당 문의" value={String(perMember(data.total, data.members.inquirers) ?? "-")} unit="건" note="접수 ÷ 문의한 회원" />
                <StatTile label="취소율" value={String(cancelRate(data.status) ?? "-")} unit="%" note="접수 중 회원이 취소한 비율" />
              </StatRow>
            </>
          )}
        </div>
      )}

      <WithdrawalReasons />
    </ReportPage>
  );
}

/** 탈퇴할 때 고른 사유. 문의와 따로 불러와서 한쪽이 실패해도 다른 쪽은 보임 */
function WithdrawalReasons() {
  const { data, isPending, isError, error, refetch } = useWithdrawalStats();
  const slices = data ? foldSlices(data.reasons.map((r) => ({ label: WITHDRAWAL_REASONS[r.reason] ?? r.reason, value: r.count })), COLORED) : [];
  const answered = data ? data.reasons.reduce((sum, r) => sum + r.count, 0) : 0;

  return (
    <ReportCard title="탈퇴 사유" note="탈퇴할 때 회원이 고른 사유, 전체 기간">
      {isPending ? (
        <Skeleton className="h-48" />
      ) : isError ? (
        isBackendMissing(error) ? <BackendPending /> : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : answered === 0 ? (
        <EmptyState title="사유를 고른 탈퇴가 아직 없어요" />
      ) : (
        <Donut stacked slices={slices} unit="건" totalLabel="사유" />
      )}
    </ReportCard>
  );
}
