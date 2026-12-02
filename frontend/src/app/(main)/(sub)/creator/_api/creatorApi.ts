import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { userKeys } from "@/entities/user";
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
}

export interface CreatorOverview {
  status: CreatorStatus;
  application: CreatorApplication | null;
  history: CreatorApplication[];
  account: PayoutAccount | null;
}

export interface Earnings {
  summary: { totalSales: number; unsettled: number; scheduled: number; paidTotal: number; feeRate: number };
  sales: { id: string; collectionTitle: string; buyerUsername: string; amount: number; fee: number; net: number; status: "PAID" | "REFUNDED"; soldAt: string }[];
  settlements: { id: string; period: string; salesAmount: number; fee: number; amount: number; status: "SCHEDULED" | "PAID" | "HELD"; paidAt: string | null }[];
}

export interface ApplyInput {
  category: CreatorCategory;
  channelUrl: string | null;
  intro: string;
  plan: string;
}

export const creatorKey = ["me", "creator"] as const;

const liveCreator = { staleTime: 0, refetchOnWindowFocus: true } as const;

export function creatorOverviewQuery() {
  return { queryKey: creatorKey, queryFn: () => http.get<CreatorOverview>("/me/creator"), ...liveCreator };
}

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
    mutationFn: (input: { bank: string; accountNumber: string; holder: string }) => http.put<PayoutAccount>("/me/creator/account", input),
    onSuccess: () => qc.invalidateQueries({ queryKey: creatorKey }),
  });
}

export const useEarnings = (enabled: boolean) => useQuery(earningsQuery(enabled));

/** 승인되면 프로필의 크리에이터 배지 · 유료 컬렉션 가격 설정이 바뀌므로 내 정보도 다시 받습니다. */
export const useRefreshMeOnApproval = () => {
  const qc = useQueryClient();
  return () => qc.invalidateQueries({ queryKey: userKeys.me() });
};
