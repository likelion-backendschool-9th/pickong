import type { ReactNode } from "react";
import { cn } from "@/shared/lib/cn";
import { Badge } from "@/shared/ui/display";
import type { SystemStatus } from "../../_api/operationsApi";
import { ago, errorRate, jobState, ERROR_RATE_LIMIT, type JobState } from "../_lib/status";
import { RefreshReuseSection } from "./RefreshReuseSection";

/** 서버가 보낼 때만 나오는 칸(환경과 결제 모드, 요청 통계, 정기 작업, 로그인 세션 끊김). 보내지 않으면 아무것도 그리지 않음 */

const PAYMENT: Record<NonNullable<SystemStatus["app"]>["paymentMode"], string> = { LIVE: "실제 결제", TEST: "테스트 결제", NOT_CONFIGURED: "설정 안 됨" };

const JOB: Record<JobState, { label: string; tone: "lime" | "neutral" | "danger" }> = {
  OK: { label: "정상", tone: "lime" },
  FAILED: { label: "실패", tone: "danger" },
  LATE: { label: "지연", tone: "danger" },
  NEVER: { label: "아직 안 돎", tone: "neutral" },
};

const when = (at: string) => new Date(at).toLocaleString("ko-KR", { timeZone: "Asia/Seoul", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", hour12: false });

function Tile({ label, value, note, danger }: { label: string; value: ReactNode; note?: string; danger?: boolean }) {
  return (
    <div className={cn("rounded-lg border px-4 py-3", danger ? "border-danger/30 bg-danger-soft" : "border-line")}>
      <dt className="text-[12px] text-ink-faint">{label}</dt>
      <dd className={cn("mt-1 text-[16px] font-bold tabular-nums", danger && "text-danger")}>{value}</dd>
      {note && <p className="mt-0.5 text-[12px] text-ink-faint">{note}</p>}
    </div>
  );
}

export function StatusExtras({ data, now }: { data: SystemStatus; now: number }) {
  const { app, traffic, jobs, refreshReuse } = data;
  const rate = traffic ? errorRate(traffic) : null;
  const wrongPayment = app?.environment === "PROD" && app.paymentMode !== "LIVE";

  return (
    <>
      {app && (
        <dl className="mt-4 grid grid-cols-2 gap-4 lg:grid-cols-4">
          <Tile label="환경" value={app.environment === "PROD" ? "운영" : app.environment === "DEV" ? "개발" : "내 컴퓨터"} />
          <Tile label="결제 모드" value={PAYMENT[app.paymentMode]} danger={wrongPayment} note={wrongPayment ? "운영 서버는 실제 결제 키를 써야 해요" : undefined} />
          <Tile label="버전" value={`v${app.version}`} note={`커밋 ${app.commit.slice(0, 7)}`} />
          <Tile label="배포 시각" value={when(app.builtAt)} note={ago(app.builtAt, now)} />
        </dl>
      )}

      {traffic && (
        <section className="mt-4">
          <h2 className="text-[14px] font-bold">최근 24시간 요청</h2>
          <dl className="mt-2 grid grid-cols-2 gap-4 lg:grid-cols-4">
            <Tile label="요청 수" value={traffic.requests24h.toLocaleString()} />
            <Tile label="서버 오류" value={`${traffic.serverErrors24h.toLocaleString()}건`} danger={rate !== null && rate >= ERROR_RATE_LIMIT}
              note={rate === null ? "요청이 없어요" : `전체의 ${rate}%${rate >= ERROR_RATE_LIMIT ? ", 기준 1% 이상" : ""}`} />
            <Tile label="느린 요청" value={`${traffic.slowRequests24h.toLocaleString()}건`} note="응답이 1초를 넘은 요청" />
            <Tile label="응답 시간 p95" value={`${traffic.p95Ms.toLocaleString()}ms`} note="요청의 95%가 이 안에 끝나요" />
          </dl>
        </section>
      )}

      {jobs && (
        <section className="mt-4">
          <h2 className="text-[14px] font-bold">정기 작업</h2>
          {jobs.length === 0 ? (
            <p className="mt-2 rounded-lg border border-line px-5 py-6 text-center text-[13px] text-ink-faint">등록된 정기 작업이 없어요</p>
          ) : (
            <div className="admin-scroll mt-2 overflow-hidden rounded-lg border border-line">
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>작업</th>
                    <th>상태</th>
                    <th>마지막 실행</th>
                    <th className="text-right">걸린 시간</th>
                    <th>다음 실행</th>
                    <th className="text-right">24시간 실패</th>
                  </tr>
                </thead>
                <tbody>
                  {jobs.map((job) => {
                    const state = jobState(job, now);
                    return (
                      <tr key={job.name}>
                        <td className="font-medium">{job.name}</td>
                        <td><Badge tone={JOB[state].tone}>{JOB[state].label}</Badge></td>
                        <td className="whitespace-nowrap tabular-nums">{job.lastRunAt ? <>{when(job.lastRunAt)} <span className="text-ink-faint">{ago(job.lastRunAt, now)}</span></> : "-"}</td>
                        <td className="text-right tabular-nums">{job.lastDurationMs === null ? "-" : job.lastDurationMs >= 1000 ? `${(job.lastDurationMs / 1000).toFixed(1)}초` : `${job.lastDurationMs}ms`}</td>
                        <td className={cn("whitespace-nowrap tabular-nums", state === "LATE" && "font-medium text-danger")}>{job.nextRunAt ? when(job.nextRunAt) : "-"}</td>
                        <td className={cn("text-right tabular-nums", job.failures24h > 0 && "font-medium text-danger")}>{job.failures24h.toLocaleString()}회</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {refreshReuse && <RefreshReuseSection reuse={refreshReuse} />}
    </>
  );
}
