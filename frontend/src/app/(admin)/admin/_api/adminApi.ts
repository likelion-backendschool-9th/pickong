import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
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

/**
 * 월 마감으로 만든 정산. 계산 규칙은 creator/_api/creatorApi.ts의 월 정산 계약과 같음 (requestedAt은 마감 시각)
 * - GET /admin/settlements?status=SCHEDULED|TRANSFERRING|DONE (SCHEDULED는 HELD 포함)
 * - POST /admin/settlements/transfers {ids}: 지급 대상만, 전부 가능할 때만 이체 중으로 바꾸고 {batchId, count, amount}
 * - GET /admin/settlements/transfers/{batchId}/file: 은행 일괄 송금 파일. 열은 은행, 계좌번호, 예금주, 금액, 받는 통장 표시
 *   전체 계좌번호가 담기므로 최고 관리자만, 받을 때마다 감사 기록. 계좌번호는 문자 칸인 엑셀(앞자리 0 보존)
 * - POST /admin/settlements/paid {ids}: 이체 중만, 전부 아니면 하나도 바꾸지 않음
 * - POST /admin/settlements/{id} {action: HOLD|RELEASE|CANCEL_TRANSFER, reason?}: HOLD는 reason 2~200자 필수, 해제하면 holdReason은 null
 * - GET /admin/settlements/{id}: 한 건과 묶인 판매(sales), 처리 기록(events, 오래된 순). 판매 합계는 salesAmount, fee와 같아야 함
 * - 마감, 보류, 해제, 파일 생성, 파일 받기, 이체 취소, 지급 완료를 누가 언제 했는지 남김. 기록은 고치거나 지우지 않음
 * - warnings는 송금 전 확인용이며 막지 않음. 이용 정지, 최근 7일(임시) 안의 계좌 변경 시각, 대기 중인 환불 요청 수
 */
export interface Settlement {
  id: string;
  requestedAt: string;
  periodFrom: string;
  periodTo: string;
  salesCount: number;
  salesAmount: number;
  fee: number;
  withholding: number;
  amount: number;
  status: "SCHEDULED" | "HELD" | "TRANSFERRING" | "PAID";
  paidAt: string | null;
  batchId: string | null;
  holdReason: string | null;
  creator: AdminUserSummary | null;
  account: { bank: string; accountNumberMasked: string; holder: string } | null;
  warnings: { suspended: boolean; accountChangedAt: string | null; pendingRefunds: number };
}

export interface SettlementDetail extends Settlement {
  sales: { id: string; soldAt: string; collectionTitle: string; buyerUsername: string; amount: number; fee: number; refunded: boolean }[];
  events: { at: string; actor: string; action: "CLOSE" | "HOLD" | "RELEASE" | "FILE_CREATED" | "FILE_DOWNLOADED" | "CANCEL_TRANSFER" | "PAID"; note: string | null }[];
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

export const useCreatorApplications = (status: "PENDING" | "REVIEWED") =>
  useQuery(creatorApplicationsQuery(status));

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

export const useSettlements = (status: "SCHEDULED" | "TRANSFERRING" | "DONE") =>
  useQuery({ queryKey: [...adminKey, "settlements", status], queryFn: () => http.get<Settlement[]>("/admin/settlements", { query: { status } }) });

/**
 * 아직 정산으로 만들지 않은 크리에이터별 누적. GET /admin/settlements/accruals
 * - 누적이나 환불 대기 금액이 있는 크리에이터만, 크리에이터 몫이 큰 순
 * - eligible=true는 최소 금액을 넘어 다음 마감 때 지급 대상이 됨. false는 이월
 */
export interface Accrual {
  creator: AdminUserSummary | null;
  account: Settlement["account"];
  minAmount: number;
  salesCount: number;
  salesAmount: number;
  fee: number;
  share: number;
  pendingShare: number;
  eligible: boolean;
}

export const useAccruals = () =>
  useQuery({ queryKey: [...adminKey, "settlements", "accruals"], queryFn: () => http.get<Accrual[]>("/admin/settlements/accruals") });

export const useSettlementDetail = (id: string) =>
  useQuery({ queryKey: [...adminKey, "settlements", "detail", id], queryFn: () => http.get<SettlementDetail>(`/admin/settlements/${encodeURIComponent(id)}`) });

export const useSettlementAction = () =>
  useAdminMutation(({ id, ...body }: { id: string; action: "HOLD" | "RELEASE" | "CANCEL_TRANSFER"; reason?: string }) =>
    http.post<Settlement>(`/admin/settlements/${id}`, body));

export const useStartTransfer = () =>
  useAdminMutation((ids: string[]) => http.post<{ batchId: string; count: number; amount: number }>("/admin/settlements/transfers", { ids }));

export const useMarkPaid = () =>
  useAdminMutation((ids: string[]) => http.post<{ count: number }>("/admin/settlements/paid", { ids }));

export const transferFileUrl = (batchId: string) => `/api/v1/admin/settlements/transfers/${encodeURIComponent(batchId)}/file`;
