import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { creatorKey, creatorOverviewQuery as overviewQuery, userKeys, type CreatorQualification } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";
import { http } from "@/shared/api/http";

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

/**
 * 월 정산 계약 (#445, 백엔드 연결 전). 크리에이터 신청 없이 서버가 매월 마감해 정산을 만듦
 * - 마감 때 어떤 정산에도 묶이지 않았고 환불 가능 기간이 지난 판매를 모아, 크리에이터 몫이 minAmount 이상이면 정산 1건
 * - 모자라면 만들지 않고 다음 달에 합산(이월)
 * - 지급액 = 크리에이터 몫 - 원천징수. 개인 기준 소득세 3%, 지방소득세는 그 10%, 각각 10원 미만 버림
 * - 상태: SCHEDULED(지급 대상) -> TRANSFERRING(송금 파일에 담음) -> PAID. HELD는 보류
 * - 정산에 묶인 판매는 환불 불가
 * - minAmount 100,000원, holdDays 7일, 매월 1일 마감은 임시 기준 (팀 결정 필요)
 * - 금액은 서버가 계산하고 화면은 보여 주기만 함
 */
export interface CreatorSettlement {
  id: string;
  requestedAt: string;
  periodFrom: string;
  periodTo: string;
  salesCount: number;
  salesAmount: number;
  fee: number;
  withholding: number;
  /** 실제 보내는 금액 */
  amount: number;
  status: "SCHEDULED" | "HELD" | "TRANSFERRING" | "PAID";
  paidAt: string | null;
}

export interface Earnings {
  summary: { totalSales: number; unsettled: number; scheduled: number; paidTotal: number; feeRate: number };
  /** 아직 정산으로 만들지 않은 금액. 다음 마감 대상 */
  payout: {
    minAmount: number;
    holdDays: number;
    salesCount: number;
    salesAmount: number;
    fee: number;
    share: number;
    withholding: number;
    amount: number;
    /** 환불 가능 기간이라 이번 마감에 들어가지 않는 크리에이터 몫 */
    pendingShare: number;
    eligible: boolean;
  };
  sales: { id: string; collectionTitle: string; buyerUsername: string; amount: number; fee: number; net: number; status: "PAID" | "REFUNDED"; soldAt: string }[];
  settlements: CreatorSettlement[];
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

export function earningsQuery(enabled: boolean) {
  return { queryKey: [...creatorKey, "earnings"] as const, queryFn: () => http.get<Earnings>("/me/creator/earnings"), enabled };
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

export const useEarnings = (enabled: boolean) => useQuery(earningsQuery(enabled));

/** 승인되면 프로필의 크리에이터 배지 · 유료 컬렉션 가격 설정이 바뀌므로 내 정보도 다시 받습니다. */
export const useRefreshMeOnApproval = () => {
  const qc = useQueryClient();
  return () => qc.invalidateQueries({ queryKey: userKeys.me() });
};
