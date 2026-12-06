"use client";

import { RefreshCw } from "lucide-react";
import { StatusExtras } from "./_components/StatusExtras";
import { findIssues, levelOf, missingMetrics, resourceUsage, type Level } from "./_lib/status";
import { cn } from "@/shared/lib/cn";
import { Skeleton } from "@/shared/ui/display";
import { useSystemStatus } from "../_api/operationsApi";
import { ApiUsageSection } from "./_components/ApiUsageSection";

const STATE = {
  UP: { label: "정상", dot: "bg-success", text: "text-success-ink" },
  DOWN: { label: "연결 실패", dot: "bg-danger", text: "text-danger" },
  NOT_CONFIGURED: { label: "설정 안 됨", dot: "bg-ink-faint", text: "text-ink-faint" },
} as const;

function uptime(seconds: number) {
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  return [days && `${days}일`, (days || hours) && `${hours}시간`, `${minutes}분`].filter(Boolean).join(" ");
}

export function StatusScreen() {
  const { data, isError, refetch, isFetching } = useSystemStatus();
  const down = data?.components.filter((c) => c.state === "DOWN") ?? [];
  // 시간은 서버가 확인한 시각을 기준으로 해서 화면이 다시 그려져도 같은 결과가 나오게 함
  const now = data ? Date.parse(data.checkedAt) : 0;
  const problems = data ? [...(down.length ? [`${down.map((c) => c.name).join(", ")}에 문제가 있어요`] : []), ...findIssues(data, now)] : [];
  const usage = data ? resourceUsage(data) : null;
  const missing = data ? missingMetrics(data) : [];

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">운영 상태</h1>
        {data && (
          <p className="flex items-center gap-2 text-[13px] text-ink-faint tabular-nums">
            {new Date(data.checkedAt).toLocaleTimeString("ko-KR")} 확인, 30초마다 갱신
            <button type="button" onClick={() => refetch()} disabled={isFetching} aria-label="지금 다시 확인"
              className="flex size-8 items-center justify-center rounded-md border border-line text-ink-sub hover:bg-fill disabled:opacity-40">
              <RefreshCw size={14} className={cn(isFetching && "animate-spin")} aria-hidden />
            </button>
          </p>
        )}
      </div>

      {isError ? (
        <p role="alert" className="mt-6 rounded-lg border border-danger/30 bg-danger-soft px-5 py-4 text-[14px] font-bold text-danger">서버 상태를 확인할 수 없어요. 서버가 꺼졌거나 연결이 끊겼을 수 있어요.</p>
      ) : !data ? (
        <Skeleton className="mt-6 h-64" />
      ) : (
        <>
          <div role={problems.length ? "alert" : undefined} className={cn("mt-6 rounded-lg border px-5 py-4 text-[14px] font-bold", problems.length ? "border-danger/30 bg-danger-soft text-danger" : "border-line text-ink")}>
            {problems.length === 0 ? (missing.length === 0 ? "확인한 항목이 모두 정상이에요" : `기본 서버 상태는 정상이에요. ${missing.join(", ")}은 아직 제공되지 않아 확인하지 못했어요`) : problems.length === 1 ? problems[0] : (
              <>
                <p>확인이 필요한 곳이 {problems.length}군데 있어요</p>
                <ul className="mt-1.5 list-disc space-y-0.5 pl-5 text-[13px] font-medium">
                  {problems.map((problem) => <li key={problem}>{problem}</li>)}
                </ul>
              </>
            )}
          </div>

          <ul className="mt-4 overflow-hidden rounded-lg border border-line">
            {data.components.map((c) => (
              <li key={c.name} className="flex items-center gap-3 border-b border-line px-5 py-3.5 text-[13px] last:border-0">
                <span className={cn("size-2.5 rounded-full", STATE[c.state].dot)} aria-hidden />
                <span className="flex-1 font-medium">{c.name}</span>
                <span className="text-ink-faint tabular-nums">{c.latencyMs === null ? "" : `${c.latencyMs}ms`}</span>
                <span className={cn("w-20 text-right font-bold", STATE[c.state].text)}>{STATE[c.state].label}</span>
              </li>
            ))}
          </ul>

          <StatusExtras data={data} now={now} />

          <dl className="mt-4 grid grid-cols-2 gap-4 lg:grid-cols-4">
            <Fact label="서버 켜진 시간" value={uptime(data.uptimeSeconds)} />
            <Fact label="메모리 사용" value={`${data.memoryUsedMb.toLocaleString()} / ${data.memoryMaxMb.toLocaleString()} MB`} usage={usage?.memory ?? null} />
            <Fact label="디스크 남은 공간" value={`${data.diskFreeGb} / ${data.diskTotalGb} GB`} usage={usage?.disk ?? null} />
            <Fact label="AI 장소 추출 실패 (24시간)" value={`${data.importFailures24h} / ${data.importRuns24h}건`} />
          </dl>

          <p className="mt-4 text-[13px] text-ink-sub">
            장애 알림(Discord): <b>{data.alertConfigured ? "연결됨" : "연결 안 됨"}</b>
            {!data.alertConfigured && " · 서버 환경 변수 DISCORD_WEBHOOK_URL을 넣고 다시 켜면 알림이 갑니다."}
          </p>
        </>
      )}
      <ApiUsageSection />
    </div>
  );
}

const LEVEL: Record<Level, { bar: string; text: string }> = {
  ok: { bar: "bg-admin-gauge", text: "text-ink-faint" },
  warn: { bar: "bg-warning", text: "font-medium text-warning" },
  danger: { bar: "bg-danger", text: "font-medium text-danger" },
};

/** usage(사용률 %)를 주면 막대와 단계별 색을 함께 보임 */
function Fact({ label, value, usage }: { label: string; value: string; usage?: number | null }) {
  const level = levelOf(usage ?? null);
  return (
    <div className="rounded-lg border border-line px-4 py-3">
      <dt className="text-[12px] text-ink-faint">{label}</dt>
      <dd className="mt-1 text-[16px] font-bold tabular-nums">{value}</dd>
      {usage !== undefined && usage !== null && (
        <div className="mt-2">
          <div className="h-1.5 rounded-full bg-fill" role="img" aria-label={`사용률 ${usage}%`}>
            <div className={cn("h-full rounded-full", LEVEL[level].bar)} style={{ width: `${Math.min(100, usage)}%` }} />
          </div>
          <p className={cn("mt-1 text-[12px] tabular-nums", LEVEL[level].text)}>{usage}% 사용{level === "danger" ? ", 곧 가득 차요" : level === "warn" ? ", 여유가 줄고 있어요" : ""}</p>
        </div>
      )}
    </div>
  );
}
