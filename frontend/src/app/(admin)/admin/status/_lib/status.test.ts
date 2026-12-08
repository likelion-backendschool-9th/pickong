import { describe, expect, it } from "vitest";
import type { SystemStatus } from "../../_api/operationsApi";
import { ago, errorRate, findIssues, jobState, levelOf, missingMetrics, percent, resourceUsage, revokedReasons } from "./status";

const NOW = Date.parse("2026-12-06T03:00:00Z");
const base = (patch: Partial<SystemStatus> = {}): SystemStatus => ({
  checkedAt: "2026-12-06T03:00:00Z", components: [], uptimeSeconds: 1, memoryUsedMb: 400, memoryMaxMb: 2000,
  diskFreeGb: 50, diskTotalGb: 100, importRuns24h: 0, importFailures24h: 0, alertConfigured: true, ...patch,
});
const job = (patch = {}) => ({ name: "사진 정리", lastRunAt: "2026-12-06T02:00:00Z", lastResult: "SUCCESS" as const, lastDurationMs: 800, nextRunAt: "2026-12-06T04:00:00Z", failures24h: 0, ...patch });

describe("운영 상태 계산", () => {
  it("사용률과 경고 단계", () => {
    expect(percent(1, 3)).toBe(33.3);
    expect(percent(1, 0)).toBeNull();
    expect(levelOf(79.9)).toBe("ok");
    expect(levelOf(80)).toBe("warn");
    expect(levelOf(89.9)).toBe("warn");
    expect(levelOf(90)).toBe("danger");
    expect(levelOf(null)).toBe("ok");
    expect(resourceUsage(base())).toEqual({ memory: 20, disk: 50 });
  });

  it("서버 오류율은 소수 둘째 자리까지, 요청이 없으면 null", () => {
    expect(errorRate({ requests24h: 10_000, serverErrors24h: 37 })).toBe(0.37);
    expect(errorRate({ requests24h: 0, serverErrors24h: 0 })).toBeNull();
  });

  it("얼마 전인지", () => {
    expect(ago("2026-12-06T02:59:30Z", NOW)).toBe("방금");
    expect(ago("2026-12-06T03:10:00Z", NOW)).toBe("방금");
    expect(ago("2026-12-06T02:57:00Z", NOW)).toBe("3분 전");
    expect(ago("2026-12-06T00:00:00Z", NOW)).toBe("3시간 전");
    expect(ago("2026-12-03T03:00:00Z", NOW)).toBe("3일 전");
  });

  it("정기 작업: 실패, 한 번도 안 돎, 예정보다 5분 넘게 늦음", () => {
    expect(jobState(job(), NOW)).toBe("OK");
    expect(jobState(job({ lastResult: "FAILED" }), NOW)).toBe("FAILED");
    expect(jobState(job({ lastRunAt: null, lastResult: null }), NOW)).toBe("NEVER");
    // 한 번도 안 돌았어도 최초 예정 시각이 5분 넘게 지났으면 늦은 것
    expect(jobState(job({ lastRunAt: null, lastResult: null, nextRunAt: "2026-12-06T02:30:00Z" }), NOW)).toBe("LATE");
    expect(jobState(job({ lastRunAt: null, lastResult: null, nextRunAt: "2026-12-06T02:58:00Z" }), NOW)).toBe("NEVER");
    expect(jobState(job({ nextRunAt: "2026-12-06T02:54:00Z" }), NOW)).toBe("LATE");
    expect(jobState(job({ nextRunAt: "2026-12-06T02:55:00Z" }), NOW)).toBe("OK");
  });
});

describe("맨 위 요약에 올릴 문제", () => {
  it("문제가 없으면 비어 있고, 새 필드가 없는 서버도 빈 배열", () => {
    expect(findIssues(base(), NOW)).toEqual([]);
    expect(findIssues(base({ jobs: [job()], traffic: { requests24h: 1000, serverErrors24h: 2, slowRequests24h: 0, p95Ms: 120 } }), NOW)).toEqual([]);
  });

  it("운영 서버의 테스트 결제 키는 문제지만 개발 서버는 아님", () => {
    const app = { version: "1.0.0", commit: "abc1234", builtAt: "2026-12-05T00:00:00Z", paymentMode: "TEST" as const };
    expect(findIssues(base({ app: { ...app, environment: "PROD" } }), NOW)).toHaveLength(1);
    expect(findIssues(base({ app: { ...app, environment: "DEV" } }), NOW)).toEqual([]);
    expect(findIssues(base({ app: { ...app, environment: "PROD", paymentMode: "NOT_CONFIGURED" } }), NOW)).toEqual(["운영 서버에 결제 설정이 없어요"]);
  });

  it("안 보낸 운영 지표를 알려 줌", () => {
    expect(missingMetrics(base())).toEqual(["환경과 결제 모드", "요청 통계", "정기 작업"]);
    expect(missingMetrics(base({ jobs: [] }))).toEqual(["환경과 결제 모드", "요청 통계"]);
  });

  it("오류율 1% 이상, 실패하거나 늦은 작업, 90% 넘는 디스크. 메모리는 요약에 올리지 않음", () => {
    const issues = findIssues(base({
      traffic: { requests24h: 1000, serverErrors24h: 10, slowRequests24h: 0, p95Ms: 100 },
      jobs: [job({ name: "결제 복구", lastResult: "FAILED" }), job({ name: "사진 정리", nextRunAt: "2026-12-06T02:00:00Z" })],
      memoryUsedMb: 1900, diskFreeGb: 5,
    }), NOW);
    expect(issues).toEqual(["서버 오류가 24시간 동안 1%예요", "결제 복구 작업의 마지막 실행이 실패했어요", "사진 정리 작업이 예정보다 늦어요", "디스크 사용이 95%예요"]);
  });

  it("세션을 끊은 원인은 아는 것부터 항상 같은 순서(없으면 0), 모르는 원인은 코드 그대로 뒤에 (#540)", () => {
    expect(revokedReasons({ revokedByReason: [{ reason: "NEW_REASON", count: 2 }, { reason: "SESSION_ENDED", count: 3 }] })).toEqual([
      { reason: "GRACE_EXPIRED", label: "유예 시간이 지난 재사용", count: 0 },
      { reason: "SESSION_ENDED", label: "이미 끝난 세션", count: 3 },
      { reason: "CONCURRENT", label: "동시 요청", count: 0 },
      { reason: "NEW_REASON", label: "NEW_REASON", count: 2 },
    ]);
  });
});
