"use client";

import { errorMessage } from "@/shared/api/errors";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { BackendPending } from "../../_components/BackendPending";
import { isBackendMissing } from "../../_lib/backendMissing";
import { ReportCard, ReportPage } from "../../_components/Report";
import { Donut, StackedArea } from "../../_components/charts";
import { useRetention } from "../_api/trafficApi";
import { StatRow, StatTile } from "../../_components/StatTile";
import { averageRetention, formatPercent, percent, stickiness, verifyRetention, visitSplit, weekLabel } from "../_lib/traffic";

/** 칸 색이 진할수록 많이 돌아온 주. 글자는 항상 같은 색 */
const tint = (rate: number | null) => (rate === null ? 0 : Math.min(0.5, (rate / 100) * 0.6));

export function RetentionScreen() {
  const { data, isPending, isError, error, refetch } = useRetention();
  const failures = data ? verifyRetention(data) : [];
  const split = data ? visitSplit(data.daily) : null;
  const weeks = data ? Math.max(0, ...data.cohorts.map((c) => c.retained.length)) : 0;
  const next = data ? averageRetention(data.cohorts, 0) : null;

  return (
    <ReportPage
      title="활성 · 재방문"
      description={data ? `${data.asOf} 기준, 하루가 끝난 값이에요. 활성 회원은 그 기간에 한 번이라도 방문한 로그인 회원이에요.` : "회원이 얼마나 자주 돌아오는지 봐요."}
    >
      {isPending ? (
        <Skeleton className="h-96" />
      ) : isError ? (
        isBackendMissing(error) ? <BackendPending /> : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          {failures.length > 0 && (
            <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-4 py-2.5 text-[13px] text-danger">
              서버 숫자가 서로 맞지 않아요: {failures.join(", ")}. 개발팀에 알려 주세요.
            </p>
          )}
          <StatRow>
            <StatTile label="일간 활성 회원 (DAU)" value={data.dau.toLocaleString()} unit="명" note={`${data.asOf} 하루`} />
            <StatTile label="주간 활성 회원 (WAU)" value={data.wau.toLocaleString()} unit="명" note="최근 7일" />
            <StatTile label="월간 활성 회원 (MAU)" value={data.mau.toLocaleString()} unit="명" note="최근 30일" />
            <StatTile label="고착도" value={formatPercent(stickiness(data.dau, data.mau)).replace("%", "")} unit="%" note="일간 ÷ 월간. 한 달 동안 온 회원 중 하루에 오는 비율" />
          </StatRow>

          {next && next.rate !== null && (
            <p className="rounded-lg bg-fill px-4 py-2.5 text-[13px] text-ink-sub">
              가입한 회원의 <b className="text-ink">{next.rate}%</b>가 다음 주에 다시 왔어요. 가입 1주 뒤 평균이고, 이미 한 주가 지난 가입 주 {data.cohorts.filter((c) => c.retained.length > 0).length}개의 {next.size.toLocaleString()}명 기준이에요.
            </p>
          )}

          <div className="grid items-start gap-4 lg:grid-cols-5">
            <div className="lg:col-span-3">
              <ReportCard title="일별 방문자" note="최근 30일, 회원과 비로그인을 쌓아서">
                <div className="py-4">
                  <StackedArea dates={data.daily.map((d) => d.date)} unit="명"
                    series={[{ label: "회원", values: data.daily.map((d) => d.members) }, { label: "비로그인", values: data.daily.map((d) => d.guests) }]} />
                </div>
              </ReportCard>
            </div>
            <div className="lg:col-span-2">
              <ReportCard title="회원과 비로그인" note="최근 30일 방문 합">
                <Donut slices={[{ label: "회원", value: split?.members ?? 0 }, { label: "비로그인", value: split?.guests ?? 0 }]} unit="명" totalLabel="방문" stacked />
                <p className="px-5 pb-4 text-[12px] leading-5 text-ink-faint">날마다 센 사람을 더한 값이라, 여러 날 온 사람은 여러 번 포함돼요.</p>
              </ReportCard>
            </div>
          </div>

          <ReportCard title="가입 주차별 재방문율" note="가입한 다음 주부터 몇 주째에 다시 왔는지">
            {data.cohorts.length === 0 ? (
              <EmptyState title="아직 가입 기록이 없어요" />
            ) : (
              <>
                <div className="admin-scroll">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>가입한 주</th>
                        <th className="text-right">가입자</th>
                        {Array.from({ length: weeks }, (_, k) => <th key={k} className="text-right whitespace-nowrap">{k + 1}주 뒤</th>)}
                      </tr>
                    </thead>
                    <tbody>
                      {data.cohorts.map((c) => (
                        <tr key={c.weekStart}>
                          <td className="whitespace-nowrap font-medium">{weekLabel(c.weekStart)}</td>
                          <td className="text-right tabular-nums">{c.size.toLocaleString()}명</td>
                          {Array.from({ length: weeks }, (_, k) => {
                            const kept = c.retained[k];
                            if (kept === undefined) return <td key={k} className="text-right text-ink-faint" aria-label="아직 지나지 않음">·</td>;
                            const rate = percent(kept, c.size);
                            return (
                              <td key={k} title={`가입자 ${c.size}명 중 ${kept}명`} className="relative text-right tabular-nums">
                                <span className="absolute inset-0 bg-primary" style={{ opacity: tint(rate) }} aria-hidden />
                                <span className="relative">{formatPercent(rate)}</span>
                              </td>
                            );
                          })}
                        </tr>
                      ))}
                    </tbody>
                    <tfoot>
                      <tr className="border-t-2 border-line font-bold">
                        <td>평균</td>
                        <td className="text-right tabular-nums">{data.cohorts.reduce((sum, c) => sum + c.size, 0).toLocaleString()}명</td>
                        {Array.from({ length: weeks }, (_, k) => {
                          const avg = averageRetention(data.cohorts, k);
                          return <td key={k} title={avg.size > 0 ? `가입자 ${avg.size}명 중 ${avg.kept}명` : undefined} className="text-right tabular-nums">{formatPercent(avg.rate)}</td>;
                        })}
                      </tr>
                    </tfoot>
                  </table>
                </div>
                <p className="border-t border-line px-5 py-3 text-[12px] leading-5 text-ink-faint">
                  칸에 올리면 사람 수가 보여요. 색이 진할수록 많이 돌아왔어요. 점은 아직 그 주가 지나지 않은 칸이에요. 가입자가 적은 주는 비율이 크게 흔들려요.
                </p>
              </>
            )}
          </ReportCard>
        </>
      )}
    </ReportPage>
  );
}
