import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { creatorKey, creatorOverviewQuery as overviewQuery, userKeys, type CreatorQualification } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import type { SettlementPage, SettlementStatus } from "@/shared/api/settlement";

/* 크리에이터: 신청 · 심사 결과 · 정산 계좌 · 수익 */

export type CreatorStatus = "NONE" | "PENDING" | "APPROVED" | "REJECTED" | "SUSPENDED";
export type CreatorCategory = "CAFE" | "FOOD" | "TRAVEL" | "CULTURE" | "ETC";
export type CreatorApplicationStatus = Exclude<CreatorStatus, "NONE" | "SUSPENDED">;

export interface CreatorApplication {
  id: string;
  category: CreatorCategory | null;
  channelUrl: string | null;
  intro: string | null;
  plan: string | null;
  status: CreatorApplicationStatus;
  submittedAt: string;
  reviewedAt: string | null;
  rejectReason: string | null;
}

export interface PayoutAccount {
  bank: string;
  accountNumberMasked: string;
  holder: string;
  updatedAt: string;
}

export interface CreatorOverview extends CreatorQualification {
  status: CreatorStatus;
  application: CreatorApplication | null;
  history: CreatorApplication[];
  account: PayoutAccount | null;
  /** 연결된 등급의 수수료율. 등급이 없으면 null이며 화면이 30%로 채우지 않습니다. */
  feeRate: number | null;
}

export interface EarningsSale {
  collectionId: string;
  collectionTitle: string;
  soldAt: string;
  amount: number;
  fee: number;
  net: number;
  refunded: boolean;
  refundStatus: string | null;
  settlementStatus: SettlementStatus | null;
}

export interface EarningsSettlement {
  requestedAt: string;
  periodFrom: string;
  periodTo: string;
  salesCount: number;
  salesAmount: number;
  fee: number;
  preTaxAmount: number;
  status: SettlementStatus;
  paidAt: string | null;
}

export interface Earnings {
  summary: { totalSales: number; unsettled: number; scheduled: number; paidTotal: number; feeRate: number | null };
  payout: {
    minAmount: number;
    salesCount: number;
    salesAmount: number;
    fee: number;
    share: number;
    pendingShare: number;
    eligible: boolean;
  };
  sales: SettlementPage<EarningsSale>;
  settlements: SettlementPage<EarningsSettlement>;
}

export interface ApplyInput {
  category: CreatorCategory;
  channelUrl: string | null;
  intro: string;
  plan: string;
}

export { creatorKey };
export const creatorOverviewQuery = () => overviewQuery<CreatorOverview>();

/**
 * 계좌 필수 계약 (#445, 백엔드 연결 전)
 * - PUT /me/creator/payout-account는 본인 회원 인증으로 등록·변경 (크리에이터 자격 정지와 별개)
 * - POST /creators/apply는 계좌가 없으면 409 PAYOUT_ACCOUNT_REQUIRED. 화면에서 막는 것만으로는 부족해 서버가 꼭 검사
 * - 관리자 승인 때도 계좌가 있는지 다시 확인
 */
export function applyCreatorMutation(qc: QueryClient) {
  return {
    mutationFn: (input: ApplyInput) => http.post<CreatorApplication>("/creators/apply", {
      category: input.category,
      intro: input.intro,
      plan: input.plan,
      channelUrl: input.channelUrl,
    }),
    onSuccess: () => qc.invalidateQueries({ queryKey: creatorKey }),
    onError: (error: unknown) => {
      if (error instanceof ApiError && error.status === 409) return qc.invalidateQueries({ queryKey: creatorKey });
    },
  };
}

export function earningsQuery(enabled: boolean, page = 0, settlementPage = 0) {
  return {
    queryKey: [...creatorKey, "earnings", page, settlementPage] as const,
    queryFn: () => http.get<Earnings>("/me/creator/earnings", { query: { page: page || undefined, settlementPage: settlementPage || undefined } }),
    enabled,
  };
}

export const useCreator = () => useQuery(creatorOverviewQuery());

export function useApplyCreator() {
  const qc = useQueryClient();
  return useMutation(applyCreatorMutation(qc));
}

export function useSavePayoutAccount() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { bank: string; accountNumber: string; holder: string }) => http.put<PayoutAccount>("/me/creator/payout-account", input),
    onSuccess: () => qc.invalidateQueries({ queryKey: creatorKey }),
  });
}

export const useEarnings = (enabled: boolean, page = 0, settlementPage = 0) => useQuery(earningsQuery(enabled, page, settlementPage));

/** 승인되면 프로필의 크리에이터 배지 · 유료 컬렉션 가격 설정이 바뀌므로 내 정보도 다시 받습니다. */
export const useRefreshMeOnApproval = () => {
  const qc = useQueryClient();
  return () => qc.invalidateQueries({ queryKey: userKeys.me() });
};
