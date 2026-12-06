"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { ReportCard, ReportPage } from "../../_components/Report";
import { TrendChart } from "../../_components/TrendChart";
import { useRetention } from "../_api/trafficApi";
import { StatRow, StatTile } from "../_components/StatTile";
import { formatPercent, percent, stickiness, verifyRetention, visitSplit, weekLabel } from "../_lib/traffic";

type Who = "members" | "guests";
const WHO: { key: Who; label: string }[] = [
  { key: "members", label: "회원" },
  { key: "guests", label: "비로그인" },
];

/** 칸 색이 진할수록 많이 돌아온 주. 글자는 항상 같은 색 */
const tint = (rate: number | null) => (rate === null ? 0 : Math.min(0.5, (rate / 100) * 0.6));

export function RetentionScreen() {
  const { data, isPending, isError, error, refetch } = useRetention();
  const [who, setWho] = useState<Who>("members");
  const failures = data ? verifyRetention(data) : [];
  const split = data ? visitSplit(data.daily) : null;
  const weeks = data ? Math.max(0, ...data.cohorts.map((c) => c.retained.length)) : 0;

  return (
    <ReportPage
      title="활성 · 재방문"
      description={data ? `${data.asOf} 기준, 하루가 끝난 값이에요. 활성 회원은 그 기간에 한 번이라도 방문한 로그인 회원이에요.` : "회원이 얼마나 자주 돌아오는지 봐요."}
    >
      {isPending ? (
        <Skeleton className="h-96" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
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

          <div className="grid items-start gap-4 lg:grid-cols-3">
            <div className="lg:col-span-2">
              <ReportCard title="일별 방문자" note="최근 30일">
                <div className="flex items-center gap-2 border-b border-line px-5 py-3" role="group" aria-label="방문자 구분">
                  {WHO.map(({ key, label }) => (
                    <button key={key} type="button" aria-pressed={who === key} onClick={() => setWho(key)}
                      className={cn("h-8 rounded-md border px-3 text-[13px]", who === key ? "border-primary bg-primary font-bold text-white" : "border-line text-ink-sub hover:bg-fill")}>
                      {label}
                    </button>
                  ))}
                </div>
                <div className="px-3 py-4">
                  <TrendChart days={data.daily.map((d) => ({ date: d.date, count: d[who] }))} label={who === "members" ? "회원 방문자" : "비로그인 방문자"} unit="명" />
                </div>
              </ReportCard>
            </div>
            <ReportCard title="회원과 비로그인" note="최근 30일 방문 합">
              {split && split.members + split.guests > 0 ? (
                <div className="space-y-4 px-5 py-5">
                  <div className="flex h-3 overflow-hidden rounded-full bg-fill" role="img" aria-label={`회원 ${formatPercent(split.memberShare)}`}>
                    <div className="bg-admin-gauge" style={{ width: `${split.memberShare ?? 0}%` }} />
                  </div>
                  <dl className="space-y-2 text-[13px]">
                    <div className="flex items-center justify-between"><dt className="flex items-center gap-2"><span className="size-2.5 rounded-sm bg-admin-gauge" aria-hidden />회원</dt><dd className="tabular-nums"><b>{formatPercent(split.memberShare)}</b> <span className="text-ink-faint">{split.members.toLocaleString()}명</span></dd></div>
                    <div className="flex items-center justify-between"><dt className="flex items-center gap-2"><span className="size-2.5 rounded-sm bg-fill ring-1 ring-line" aria-hidden />비로그인</dt><dd className="tabular-nums"><b>{formatPercent(percent(split.guests, split.members + split.guests))}</b> <span className="text-ink-faint">{split.guests.toLocaleString()}명</span></dd></div>
                  </dl>
                  <p className="text-[12px] leading-5 text-ink-faint">날마다 센 사람을 더한 값이라, 여러 날 온 사람은 여러 번 포함돼요.</p>
                </div>
              ) : (
                <EmptyState title="방문 기록이 없어요" />
              )}
            </ReportCard>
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
