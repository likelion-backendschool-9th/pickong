import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/** 운영 상태, 감사 기록, 댓글, 탈퇴 분석, 콘텐츠 성과의 응답 타입과 조회 */
export interface SystemStatus {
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
  /**
   * 아래 세 가지는 서버가 보낼 때만 그림. 없으면 화면이 해당 칸을 그리지 않음
   * app: 환경, 버전, 배포 시각, 결제 모드. 운영(PROD)인데 paymentMode 가 LIVE 가 아니면 화면이 경고함.
   *   TEST 키로 결제하면 테스트 결제가 매출처럼 쌓일 수 있음
   * traffic: 최근 24시간 요청 수, 서버 오류(5xx) 수, 1초를 넘은 요청 수, 응답 시간 p95(밀리초)
   * jobs: 정기 작업마다 마지막 실행 시각과 결과, 걸린 시간, 다음 실행 예정, 최근 24시간 실패 횟수.
   *   한 번도 안 돌았으면 lastRunAt 과 lastResult 가 null
   * refreshReuse: 최근 days일(오늘 포함) 폐기된 Refresh Token이 다시 온 경우(#540). 집계를 못 읽으면 null.
   *   graceRetries 는 응답을 못 받은 재시도로 보고 로그인을 유지한 수, revoked 는 재사용(탈취 의심)으로 세션을 끊은 수.
   *   revokedByReason 은 끊은 원인별(있는 것만), elapsed 는 폐기 후 다시 오기까지 걸린 시간 구간별(모든 구간, 짧은 순)
   */
  app?: { environment: "PROD" | "DEV" | "LOCAL"; version: string; commit: string; builtAt: string; paymentMode: "LIVE" | "TEST" | "NOT_CONFIGURED" };
  traffic?: { requests24h: number; serverErrors24h: number; slowRequests24h: number; p95Ms: number };
  jobs?: { name: string; lastRunAt: string | null; lastResult: "SUCCESS" | "FAILED" | null; lastDurationMs: number | null; nextRunAt: string | null; failures24h: number }[];
  refreshReuse?: RefreshReuse | null;
}

export interface RefreshReuse {
  days: number;
  graceRetries: number;
  revoked: number;
  revokedByReason: { reason: string; count: number }[];
  elapsed: { bucket: string; graceRetries: number; revoked: number }[];
}

export interface AuditLog {
  id: number;
  createdAt: string;
  adminUsername: string;
  /** 지금 역할 (SUPER_ADMIN · OPERATOR · STAFF) */
  adminRole: string;
  actionType: string;
  targetType: string | null;
  targetId: number | null;
  targetName: string | null;
  reason: string | null;
  detail: string | null;
  sourceReportId: number | null;
}

export interface AuditLogFilter {
  action: string;
  adminUsername: string;
  from: string;
  to: string;
}

export interface AdminComment {
  id: number;
  feedId: string;
  content: string;
  authorUsername: string;
  authorName: string;
  reply: boolean;
  hidden: boolean;
  reportCount: number;
  createdAt: string;
}

export interface WithdrawalStats {
  totalUsers: number;
  withdrawnUsers: number;
  reasons: { reason: string; count: number }[];
  months: { month: string; count: number }[];
  recentDetails: { requestedOn: string; reason: string; detail: string }[];
}

export interface ContentPerformance {
  feeds: { id: string; title: string; authorUsername: string; likes: number; bookmarks: number; comments: number; imageUrl: string | null }[];
  places: { name: string; region: string | null; saves: number; imageUrl: string | null }[];
  regions: { name: string; count: number }[];
  authors: { name: string; count: number }[];
  /**
   * 기간과 개수 계약. GET /admin/stats/contents?days={0|7|30|90}&limit={10|100}
   * days=0은 전체 기간, 아니면 최근 days일에 생긴 반응과 게시물만 셈. limit은 네 목록 모두에 적용
   * 서버와 Mock은 실제 적용값을 applied로 반환함
   */
  applied?: { days: number; limit: number };
}

export const useSystemStatus = () =>
  useQuery({
    queryKey: ["admin", "system-status"],
    queryFn: () => http.get<SystemStatus>("/admin/system-status"),
    refetchInterval: 30_000,
    retry: false,
  });

export const fetchAuditLogs = (filter: AuditLogFilter, page: number) => {
  const params = new URLSearchParams({ page: String(page) });
  for (const [key, value] of Object.entries(filter)) if (value.trim()) params.set(key, value.trim());
  return http.get<{ items: AuditLog[]; hasNext: boolean }>(`/admin/audit-logs?${params}`);
};

/** 페이지를 모두 모은 뒤, CSV를 만들기 직전에 한 번 호출합니다. 관리자 id는 보내지 않습니다. */
export const recordAuditLogExport = (filter: AuditLogFilter, summary: { rowCount: number; truncated: boolean }) =>
  http.post<void>("/admin/audit-logs/export", {
    action: filter.action.trim() || null,
    adminUsername: filter.adminUsername.trim() || null,
    from: filter.from.trim() || null,
    to: filter.to.trim() || null,
    rowCount: summary.rowCount,
    truncated: summary.truncated,
  }, { expectedStatus: 204 });

export const useAuditLogs = (filter: AuditLogFilter, page: number) =>
  useQuery({
    queryKey: ["admin", "audit-logs", filter, page],
    queryFn: () => fetchAuditLogs(filter, page),
    placeholderData: keepPreviousData,
    retry: false,
  });

export const useAdminComments = (query: string, filter: string, page: number) =>
  useQuery({
    queryKey: ["admin", "comments", query, filter, page],
    queryFn: () => {
      const params = new URLSearchParams({ q: query, filter, page: String(page) });
      return http.get<{ items: AdminComment[]; hasNext: boolean }>(`/admin/comments?${params}`);
    },
    placeholderData: keepPreviousData,
    retry: false,
  });

export function useSetCommentHidden() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, hidden, reason }: { id: number; hidden: boolean; reason: string }) =>
      http.patch<void>(`/admin/comments/${id}`, { hidden, reason: reason || null }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["admin", "comments"] }),
  });
}

export const useWithdrawalStats = () =>
  useQuery({
    queryKey: ["admin", "stats", "withdrawals"],
    queryFn: () => http.get<WithdrawalStats>("/admin/stats/withdrawals"),
    retry: false,
  });

export const useContentPerformance = (days = 0, limit = 10) =>
  useQuery({
    queryKey: ["admin", "stats", "contents", days, limit],
    queryFn: () => http.get<ContentPerformance>("/admin/stats/contents", { query: { days, limit } }),
    placeholderData: keepPreviousData,
    retry: false,
  });

export type UsageMetric = "visitors" | "signups" | "feeds" | "likes" | "comments" | "feedBookmarks" | "placeSaves";

/** 고른 기간의 이용 추이 (#441). previous는 바로 앞의 같은 길이 기간 */
export interface UsageTrend {
  days: number;
  daily: ({ date: string } & Record<UsageMetric, number>)[];
  previous: Record<UsageMetric, number>;
  activation: { signups: number; savedPlace: number; posted: number };
  waiting: { oldestReportAt: string | null; oldestSubmissionAt: string | null };
  ai: { runs: number; failures: number; costUsd: number; previousCostUsd: number };
}

export const useUsageTrend = (days: number) =>
  useQuery({
    queryKey: ["admin", "stats", "usage", days],
    queryFn: () => http.get<UsageTrend>(`/admin/stats/usage?days=${days}`),
    placeholderData: keepPreviousData,
    retry: false,
  });

/** 지역 지도, 최근 활동, 시간대 분포 (#441) */
export interface RegionStat {
  name: string;
  feeds: number;
  saves: number;
}

export interface RegionShape {
  code: string;
  name: string;
  geometry: string;
}

export interface ActivityEvent {
  type: "SIGNUP" | "FEED" | "COMMENT" | "REPORT";
  at: string;
  username: string;
  feedId: string | null;
}

export interface HeatCell {
  dayOfWeek: number;
  hour: number;
  count: number;
}

export const useRegionStats = () =>
  useQuery({ queryKey: ["admin", "stats", "regions"], queryFn: () => http.get<RegionStat[]>("/admin/stats/regions"), retry: false });

/** 경계는 바뀌지 않아 한 번만 받음 */
export const useRegionShapes = () =>
  useQuery({ queryKey: ["admin", "stats", "region-shapes"], queryFn: () => http.get<RegionShape[]>("/admin/stats/region-shapes"), staleTime: Infinity, retry: false });

export const useRecentActivity = () =>
  useQuery({ queryKey: ["admin", "stats", "activity"], queryFn: () => http.get<ActivityEvent[]>("/admin/stats/activity"), refetchInterval: 60_000, retry: false });

export const useHeatmap = (days: number) =>
  useQuery({
    queryKey: ["admin", "stats", "heatmap", days],
    queryFn: () => http.get<{ days: number; cells: HeatCell[] }>(`/admin/stats/heatmap?days=${days}`),
    placeholderData: keepPreviousData,
    retry: false,
  });
