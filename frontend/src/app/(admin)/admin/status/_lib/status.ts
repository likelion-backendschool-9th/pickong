import type { SystemStatus } from "../../_api/operationsApi";

/** 운영 상태 화면의 계산. 서버 숫자를 다시 만들지 않고 비율, 경고 단계, 문제 문구만 다룸 */

export type Level = "ok" | "warn" | "danger";

/** 사용률(%)이 이 값 이상이면 주의, 위험 */
export const WARN_AT = 80;
export const DANGER_AT = 90;
/** 서버 오류율(%)이 이 값 이상이면 문제로 봄 */
export const ERROR_RATE_LIMIT = 1;
/** 정기 작업이 다음 실행 예정보다 이만큼 늦으면 지연 */
export const OVERDUE_MS = 5 * 60_000;

/** 소수 첫째 자리까지의 백분율. 나눌 값이 없으면 null */
export function percent(part: number, whole: number): number | null {
  return whole > 0 ? Math.round((part / whole) * 1000) / 10 : null;
}

export const levelOf = (value: number | null): Level => (value === null ? "ok" : value >= DANGER_AT ? "danger" : value >= WARN_AT ? "warn" : "ok");

export const resourceUsage = (data: Pick<SystemStatus, "memoryUsedMb" | "memoryMaxMb" | "diskFreeGb" | "diskTotalGb">) => ({
  memory: percent(data.memoryUsedMb, data.memoryMaxMb),
  disk: percent(data.diskTotalGb - data.diskFreeGb, data.diskTotalGb),
});

/** 서버 오류율(%). 소수 둘째 자리까지. 요청이 없으면 null */
export function errorRate(traffic: { requests24h: number; serverErrors24h: number }): number | null {
  return traffic.requests24h > 0 ? Math.round((traffic.serverErrors24h / traffic.requests24h) * 10_000) / 100 : null;
}

/** 얼마 전인지. 미래이거나 1분 안이면 방금 */
export function ago(at: string, now: number): string {
  const minutes = Math.floor((now - Date.parse(at)) / 60_000);
  if (minutes < 1) return "방금";
  if (minutes < 60) return `${minutes}분 전`;
  if (minutes < 60 * 24) return `${Math.floor(minutes / 60)}시간 전`;
  return `${Math.floor(minutes / (60 * 24))}일 전`;
}

type Job = NonNullable<SystemStatus["jobs"]>[number];
export type JobState = "FAILED" | "LATE" | "NEVER" | "OK";

/** 마지막 실행이 실패했거나, 예정보다 늦었거나, 한 번도 안 돌았는지 */
export function jobState(job: Job, now: number): JobState {
  if (job.lastResult === "FAILED") return "FAILED";
  if (!job.lastRunAt) return "NEVER";
  if (job.nextRunAt && Date.parse(job.nextRunAt) + OVERDUE_MS < now) return "LATE";
  return "OK";
}

/** 맨 위 요약에 올릴 문제. 연결 실패는 화면이 따로 알리므로 여기에 넣지 않음. 없으면 빈 배열 */
export function findIssues(data: SystemStatus, now: number): string[] {
  const issues: string[] = [];
  if (data.app?.environment === "PROD") {
    if (data.app.paymentMode === "TEST") issues.push("운영 서버가 테스트 결제 키를 쓰고 있어요. 결제와 매출 기록을 확인해 주세요");
    if (data.app.paymentMode === "NOT_CONFIGURED") issues.push("운영 서버에 결제 설정이 없어요");
  }
  if (data.traffic) {
    const rate = errorRate(data.traffic);
    if (rate !== null && rate >= ERROR_RATE_LIMIT) issues.push(`서버 오류가 24시간 동안 ${rate}%예요`);
  }
  for (const job of data.jobs ?? []) {
    const state = jobState(job, now);
    if (state === "FAILED") issues.push(`${job.name} 작업의 마지막 실행이 실패했어요`);
    if (state === "LATE") issues.push(`${job.name} 작업이 예정보다 늦어요`);
  }
  const usage = resourceUsage(data);
  if (levelOf(usage.memory) === "danger") issues.push(`메모리 사용이 ${usage.memory}%예요`);
  if (levelOf(usage.disk) === "danger") issues.push(`디스크 사용이 ${usage.disk}%예요`);
  return issues;
}
