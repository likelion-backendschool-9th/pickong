import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import type { SettlementAmount, SettlementPage, SettlementSale, SettlementStatus } from "@/shared/api/settlement";
import type { AdminContent, AdminUserFilter, AdminUserSummary, SanctionType } from "../_lib/models";
import { adminKey, invalidateModerationQueries } from "./cache";
import { moderationApi } from "./moderationApi";

/*
 * 관리자 API. 실제 백엔드는 /api/v1/admin/**에서 관리자 계정 토큰만 받습니다 (common_blueprint.md 5.1).
 * 확정된 목록 계약은 페이지네이션 없는 배열입니다.
 */

export type ReportTarget = "POST" | "COMMENT" | "USER" | "COLLECTION";
export type ReportAction = "DISMISS" | "HIDE_CONTENT" | "SANCTION_USER";

export interface Report {
  id: string;
  targetType: ReportTarget;
  targetId: string;
  target: {
    text: string;
    imageUrl: string | null;
    link: string | null;
    snapshot: { text: string | null; imageUrl: string | null } | null;
    current: { text: string | null; imageUrl: string | null } | null;
    modified: boolean | null;
    visibility: "LIVE" | "HIDDEN" | "DELETED" | "UNAVAILABLE";
    /**
     * 신고 증거 사진 (#362). url은 서명 주소(받은 시점부터 최소 30분 유효), order는 스냅샷 글의 [사진 n] 번호.
     * 게시물이 지워져도 처리 전까지 남음
     */
    images: { url: string; order: number }[];
  };
  reportedUser: AdminUserSummary | null;
  reporter: AdminUserSummary | null;
  reason: string;
  detail: string;
  createdAt: string;
  status: "PENDING" | "RESOLVED";
  resolution: { action: ReportAction; memo: string; resolvedAt: string } | null;
}

export interface CreatorApplicant {
  username: string;
  nickname: string;
  profileImageUrl: string | null;
}

export interface CreatorApplicationReview {
  id: string;
  applicant: CreatorApplicant | null;
  category: string | null;
  channelUrl: string | null;
  intro: string | null;
  plan: string | null;
  status: "PENDING" | "APPROVED" | "REJECTED";
  reviewable: boolean;
  submittedAt: string;
  reviewedAt: string | null;
  rejectReason: string | null;
}

/**
 * 환불 규정 (#445). 서버가 꼭 검사하고, 화면의 버튼 잠금만 믿지 않음
 * - 승인 가능: 첫 열람 전, 구매 후 7일 안에 신청(처리일이 아닌 신청일), 정산 전. 열람한 구매는 예외 없이 불가
 * - 안 되면 POST 승인은 409 REFUND_BLOCKED. 거절은 사유 필수
 * - 환불 대기 중인 판매는 월 마감에 넣지 않음 (넣으면 이중 지급). 거절되면 다시 정산 대상
 * - 카드 취소에 실패하면 대기 상태를 유지하고 실패를 기록. 동시에 처리하면 나중 요청은 409
 * - 누가 언제 처리했는지(processedBy, processedAt) 남김
 */
export interface RefundRequest {
  processingStatus?: "REQUESTED" | "PROCESSING" | "CANCEL_UNKNOWN" | "REJECTED" | "COMPLETED";
  viewedAt: string | null;
  settlementId: string | null;
  blockedReason: "VIEWED" | "EXPIRED" | "SETTLED" | null;
  processedBy: string | null;
  refundDeadline: string;
  id: string;
  collection: { id: string; title: string; coverImageUrl: string | null; ownerNickname: string } | null;
  buyer: { username: string; nickname: string } | null;
  amount: number;
  method: string | null;
  card: { company: string; installment: number } | null;
  purchasedAt: string;
  status: "PAID" | "REFUND_REQUESTED" | "REFUNDED" | "REFUND_REJECTED";
  refund: { reason: string; detail: string; requestedAt: string; processedAt: string | null; rejectReason: string | null } | null;
}

export interface Settlement extends SettlementAmount {
  holdReason: string | null;
  releasable: boolean;
  creator: AdminUserSummary | null;
  warnings: { suspended: boolean; accountChangedAt: string | null; pendingRefunds: number };
}

export interface SettlementDetail extends Settlement {
  account: { bank: string; accountNumberMasked: string; holder: string; updatedAt: string } | null;
  accountUnavailable: boolean;
  sales: SettlementPage<SettlementSale>;
  events: SettlementPage<{
    id: string; at: string; actor: string; action: string; fromStatus: string | null; toStatus: string; note: string | null;
  }>;
}

export interface AdminSummary {
  pendingReports: number;
  pendingCreatorApplications: number;
  pendingRefunds: number;
  scheduledSettlements: number;
  sanctionedUsers: number;
  hiddenContents: number;
}

/** 처리하면 대시보드 숫자와 목록이 함께 바뀌므로 관리자 데이터 전체를 다시 받습니다. */
function useAdminMutation<T, R>(fn: (input: T) => Promise<R>, moderation = false) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => moderation ? invalidateModerationQueries(qc) : qc.invalidateQueries({ queryKey: adminKey }),
    onError: (error) => {
      if (moderation && error instanceof ApiError && (error.status === 409 || error.status === 404)) {
        return invalidateModerationQueries(qc);
      }
    },
  });
}

export interface AdminStats {
  todayVisitors: number;
  totalUsers: number;
  totalFeeds: number;
  totalPlaces: number;
  /** 최근 14일, 오래된 날짜부터 */
  dailyVisitors: { date: string; count: number }[];
  dailySignups?: { date: string; count: number }[];
  dailyFeeds?: { date: string; count: number }[];
  activeUsers7d?: number;
  todayMemberVisitors?: number;
  publicFeeds?: number;
  feedsWithPlace?: number;
  /** 환불 대기와 지급 예정 정산. 백엔드에 결제가 생기기 전에는 없음 */
  pendingRefunds?: number;
  scheduledSettlements?: number;
  /** 최근 14일 상위 5개. source가 null이면 직접 방문 */
  sources?: { source: string | null; count: number }[];
}

export const useAdminSummary = (enabled = true) => useQuery({
  queryKey: [...adminKey, "summary"],
  queryFn: () => http.get<AdminSummary>("/admin/summary"),
  enabled,
});

/** 방문자와 전체 수치 (#428) */
export const useAdminStats = (enabled = true) => useQuery({
  queryKey: [...adminKey, "stats"],
  queryFn: () => http.get<AdminStats>("/admin/stats"),
  enabled,
});

export const useReports = (status: Report["status"]) =>
  useQuery({ queryKey: [...adminKey, "reports", status], queryFn: () => http.get<Report[]>("/admin/reports", { query: { status } }) });

export const useResolveReport = () => {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...body }: { id: string; action: ReportAction; memo: string; sanctionType?: SanctionType }) =>
      http.post<Report>(`/admin/reports/${id}/resolve`, body),
    onSuccess: () => invalidateModerationQueries(qc),
    onError: (error) => {
      if (error instanceof ApiError && (error.status === 409 || error.status === 404)) {
        return invalidateModerationQueries(qc);
      }
    },
  });
};

export const useAdminUsers = (q: string, filter: AdminUserFilter) =>
  useQuery({
    queryKey: [...adminKey, "users", q, filter],
    queryFn: () => moderationApi.users(q, filter),
    placeholderData: (prev) => prev,
  });

export const useSanctionUser = () =>
  useAdminMutation(moderationApi.sanction, true);

export const useLiftSanction = () => useAdminMutation(moderationApi.revoke, true);

export const useAdminContents = (type: AdminContent["type"], q: string) =>
  useQuery({
    queryKey: [...adminKey, "contents", type, q],
    queryFn: () => moderationApi.feeds(q),
    enabled: type === "POST",
  });

/** 관리자 게시물 상세 (#578). 숨김 처리 뒤에는 adminKey 전체를 무효화하므로 함께 새로 받음 */
export const useAdminFeed = (id: string) =>
  useQuery({ queryKey: [...adminKey, "contents", "POST", "detail", id], queryFn: () => moderationApi.feed(id) });

export const useSetContentHidden = () =>
  useAdminMutation(moderationApi.setHidden, true);

export const creatorReviewKey = {
  all: [...adminKey, "creator-applications"] as const,
  list: (status: "PENDING" | "REVIEWED") => [...adminKey, "creator-applications", status] as const,
  count: [...adminKey, "creator-applications", "count"] as const,
};

/** 다른 관리자의 심사와 새 신청이 보이도록 이 조회만 포커스에 다시 받습니다. 공통 설정은 그대로입니다. */
const liveReview = { staleTime: 0, refetchOnWindowFocus: true } as const;

function refreshCreatorReview(client: QueryClient) {
  return client.invalidateQueries({ queryKey: creatorReviewKey.all });
}

export type CreatorReviewInput =
  | { id: string; approve: true; rejectReason?: never }
  | { id: string; approve: false; rejectReason: string };

export function creatorApplicationsQuery(status: "PENDING" | "REVIEWED") {
  return {
    queryKey: creatorReviewKey.list(status),
    queryFn: () => http.get<CreatorApplicationReview[]>("/admin/creators/apply", { query: { status } }),
    ...liveReview,
  };
}

export function creatorApplicationCountQuery() {
  return {
    queryKey: creatorReviewKey.count,
    queryFn: () => http.get<{ pendingCreatorApplications: number }>("/admin/creators/apply/count"),
    ...liveReview,
  };
}

export function reviewCreatorMutation(client: QueryClient) {
  return {
    mutationFn: ({ id, approve, rejectReason }: CreatorReviewInput) =>
      http.patch<CreatorApplicationReview>(`/admin/creators/apply/${id}`, approve ? { approve: true } : { approve: false, rejectReason }),
    onSuccess: () => refreshCreatorReview(client),
    onError: (error: unknown) => {
      if (error instanceof ApiError && (error.status === 404 || error.status === 409)) return refreshCreatorReview(client);
    },
  };
}

export const useCreatorApplications = (status: "PENDING" | "REVIEWED", enabled = true) =>
  useQuery({ ...creatorApplicationsQuery(status), enabled });

export const usePendingCreatorApplicationCount = (enabled = true) =>
  useQuery({ ...creatorApplicationCountQuery(), enabled });

export function useReviewCreator() {
  const client = useQueryClient();
  return useMutation(reviewCreatorMutation(client));
}

export const useRefundRequests = (status: "PENDING" | "DONE") =>
  useQuery({
    queryKey: [...adminKey, "refunds", status],
    queryFn: () => http.get<RefundRequest[]>("/admin/refunds", { query: { status } }),
    refetchInterval: (query) => query.state.data?.some((item) =>
      item.processingStatus === "PROCESSING" || item.processingStatus === "CANCEL_UNKNOWN") ? 15_000 : false,
  });

export function useProcessRefund() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...body }: { id: string; approve: boolean; rejectReason: string }) =>
      http.post<RefundRequest>(`/admin/refunds/${id}`, body),
    onSuccess: () => qc.invalidateQueries({ queryKey: adminKey }),
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) {
        return qc.invalidateQueries({ queryKey: [...adminKey, "refunds"] });
      }
    },
  });
}

export const useSettlements = (status: "SCHEDULED" | "DONE", q: string, page: number, enabled: boolean) =>
  useQuery({
    queryKey: [...adminKey, "settlements", status, q, page],
    queryFn: () => http.get<SettlementPage<Settlement>>("/admin/settlements", { query: { status, q, page } }),
    enabled,
  });

export interface Accrual {
  creator: AdminUserSummary | null;
  minAmount: number;
  salesCount: number;
  salesAmount: number;
  fee: number;
  share: number;
  pendingShare: number;
  eligible: boolean;
}

export const useAccruals = (page: number, enabled: boolean) =>
  useQuery({
    queryKey: [...adminKey, "settlements", "accruals", page],
    queryFn: () => http.get<SettlementPage<Accrual>>("/admin/settlements/accruals", { query: { page } }),
    enabled,
  });

export const useSettlementDetail = (id: string, salePage: number, eventPage: number) =>
  useQuery({
    queryKey: [...adminKey, "settlements", "detail", id, salePage, eventPage],
    queryFn: () => http.get<SettlementDetail>(`/admin/settlements/${encodeURIComponent(id)}`, { query: { salePage, eventPage } }),
  });

export function useSettlementAction() {
  const qc = useQueryClient();
  const refresh = () => qc.invalidateQueries({ queryKey: [...adminKey, "settlements"] });
  return useMutation({
    mutationFn: ({ id, ...body }: { id: string; action: "HOLD" | "RELEASE"; reason?: string }) =>
      http.post<{ id: string; status: SettlementStatus }>(`/admin/settlements/${encodeURIComponent(id)}`, body),
    onSuccess: refresh,
    onError: (error) => {
      if (error instanceof ApiError && (error.status === 404 || error.status === 409)) return refresh();
    },
  });
}
