"use client";

import { useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import { cn } from "@/shared/lib/cn";
import { Skeleton } from "@/shared/ui/display";

interface SystemStatus {
  checkedAt: string;
  components: { name: string; state: "UP" | "DOWN" | "NOT_CONFIGURED"; latencyMs: number | null }[];
  uptimeSeconds: number;
  memoryUsedMb: number;
  memoryMaxMb: number;
  diskFreeGb: number;
  diskTotalGb: number;
  importRuns24h: number;
  importFailures24h: number;
  alertConfigured: boolean;
}

const STATE = {
  UP: { label: "정상", dot: "bg-[#16a34a]", text: "text-[#15803d]" },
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
  const { data, isError } = useQuery({
    queryKey: ["admin", "system-status"],
    queryFn: () => http.get<SystemStatus>("/admin/system-status"),
    refetchInterval: 30_000,
    retry: false,
  });
  const down = data?.components.filter((c) => c.state === "DOWN") ?? [];

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">운영 상태</h1>
        {data && <p className="text-[13px] text-ink-faint tabular-nums">{new Date(data.checkedAt).toLocaleTimeString("ko-KR")} 확인, 30초마다 갱신</p>}
      </div>

      {isError ? (
        <p role="alert" className="mt-6 rounded-lg border border-danger/30 bg-danger-soft px-5 py-4 text-[14px] font-bold text-danger">서버 상태를 확인할 수 없어요. 서버가 꺼졌거나 연결이 끊겼을 수 있어요.</p>
      ) : !data ? (
        <Skeleton className="mt-6 h-64" />
      ) : (
        <>
          <p className={cn("mt-6 rounded-lg border px-5 py-4 text-[14px] font-bold", down.length ? "border-danger/30 bg-danger-soft text-danger" : "border-line text-ink")}>
            {down.length ? `${down.map((c) => c.name).join(", ")}에 문제가 있어요` : "확인한 항목이 모두 정상이에요"}
          </p>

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

          <dl className="mt-4 grid grid-cols-2 gap-4 lg:grid-cols-4">
            <Fact label="서버 켜진 시간" value={uptime(data.uptimeSeconds)} />
            <Fact label="메모리 사용" value={`${data.memoryUsedMb.toLocaleString()} / ${data.memoryMaxMb.toLocaleString()} MB`} />
            <Fact label="디스크 남은 공간" value={`${data.diskFreeGb} / ${data.diskTotalGb} GB`} />
            <Fact label="AI 장소 추출 실패 (24시간)" value={`${data.importFailures24h} / ${data.importRuns24h}건`} />
          </dl>

          <p className="mt-4 text-[13px] text-ink-sub">
            장애 알림(Discord): <b>{data.alertConfigured ? "연결됨" : "연결 안 됨"}</b>
            {!data.alertConfigured && " · 서버 환경 변수 DISCORD_WEBHOOK_URL을 넣고 다시 켜면 알림이 갑니다."}
          </p>
        </>
      )}
    </div>
  );
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-line px-4 py-3">
      <dt className="text-[12px] text-ink-faint">{label}</dt>
      <dd className="mt-1 text-[16px] font-bold tabular-nums">{value}</dd>
    </div>
  );
}
