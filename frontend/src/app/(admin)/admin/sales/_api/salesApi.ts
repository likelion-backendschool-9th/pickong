import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/**
 * 매출 응답 계약 (#442). 백엔드는 #440의 collection_purchases가 병합된 뒤에 연결
 *
 * 집계 규칙
 * 1. payments의 APPROVED 합계는 쓰지 않음 (전액 취소돼도 APPROVED로 남음)
 * 2. 판매는 구매의 created_at(토스 승인 시각), 환불은 REFUNDED 구매의 updated_at(취소를 확인한 시각)
 * 3. 날짜는 한국 시간, from과 to는 모두 포함
 * 4. 수수료는 저장된 fee_amount의 합. 율로 다시 계산하지 않음
 * 5. 삭제, 숨김 컬렉션과 탈퇴한 판매자의 금액도 포함
 * 6. 금액은 모두 원 단위 정수. 화면은 서버 값을 보여 주기만 하고 금액을 만들지 않음
 */
export interface Amounts {
  salesCount: number;
  /** 기간에 결제된 금액. 나중에 환불된 것도 포함 */
  gross: number;
  refundCount: number;
  /** 기간에 환불된 금액 (양수) */
  refund: number;
  /** gross - refund. 음수일 수 있음 */
  net: number;
  /** 기간 판매분의 수수료 */
  fee: number;
  refundedFee: number;
  /** fee - refundedFee */
  netFee: number;
  /** net - netFee. 정산을 마쳤다는 뜻이 아님 */
  creatorShare: number;
}

export type DailyAmounts = Amounts & { date: string };

export interface CollectionSales extends Amounts {
  collectionId: string;
  title: string;
  /** 탈퇴한 판매자는 null */
  sellerUsername: string | null;
}

export interface SellerSales extends Amounts {
  /** 판매자를 구분하는 공개 식별자. 탈퇴한 판매자가 여럿이어도 합치지 않음 */
  sellerId: string;
  sellerUsername: string | null;
}

export type IssueType = "STUCK_APPROVING" | "PG_MISMATCH" | "AMOUNT_MISMATCH" | "MISSING_PURCHASE";

/** 사람이 토스 상점관리자와 대조해야 하는 결제. 기간과 관계없이 남아 있는 것 전부 */
export interface PaymentIssue {
  type: IssueType;
  orderId: string;
  amount: number;
  occurredAt: string;
  code: string | null;
}

export interface SalesReport {
  from: string;
  to: string;
  generatedAt: string;
  summary: Amounts;
  /** 바로 앞의 같은 일수 */
  previous: Amounts;
  /** from부터 to까지 거래가 없는 날도 0으로 채움 */
  daily: DailyAmounts[];
  /** 순 거래액 상위 10 */
  collections: CollectionSales[];
  sellers: SellerSales[];
  issues: PaymentIssue[];
}

/** 원장 한 줄. 환불 줄은 금액, 수수료, 크리에이터 몫이 음수 */
export interface LedgerEntry {
  type: "SALE" | "REFUND";
  occurredAt: string;
  purchaseId: number;
  orderId: string;
  collectionTitle: string;
  sellerUsername: string | null;
  method: string | null;
  amount: number;
  /** 0부터 1 */
  feeRate: number;
  fee: number;
  creatorShare: number;
}

export interface LedgerPage {
  items: LedgerEntry[];
  total: number;
  hasNext: boolean;
}

export interface Period {
  from: string;
  to: string;
}

const query = ({ from, to }: Period) => `from=${from}&to=${to}`;

export const useSalesReport = (period: Period, enabled: boolean) =>
  useQuery({
    queryKey: ["admin", "sales", "report", period],
    queryFn: () => http.get<SalesReport>(`/admin/sales/report?${query(period)}`),
    placeholderData: keepPreviousData,
    enabled,
    retry: false,
  });

export const useSalesLedger = (period: Period, type: string, page: number, enabled: boolean) =>
  useQuery({
    queryKey: ["admin", "sales", "ledger", period, type, page],
    queryFn: () => http.get<LedgerPage>(`/admin/sales/ledger?${query(period)}&type=${type}&page=${page}`),
    placeholderData: keepPreviousData,
    enabled,
    retry: false,
  });

/** 전체보기 한 쪽. totals는 쪽과 관계없이 기간 전체의 합 */
export interface SalesPage<T> {
  items: T[];
  total: number;
  hasNext: boolean;
  totals: Amounts;
}

export function useSalesGroups<T extends CollectionSales | SellerSales>(kind: "collections" | "sellers", period: Period, page: number) {
  return useQuery({
    queryKey: ["admin", "sales", kind, period, page],
    queryFn: () => http.get<SalesPage<T>>(`/admin/sales/${kind}?${query(period)}&page=${page}`),
    placeholderData: keepPreviousData,
    retry: false,
  });
}

export type MonthlyAmounts = Amounts & {
  /** YYYY-MM */
  month: string;
  /** 끝난 달이면 true. 진행 중인 달은 false */
  closed: boolean;
};

/** 월별 매출표. 1월부터 이번 달(지난 해는 12월)까지 */
export interface SalesStatement {
  year: number;
  generatedAt: string;
  months: MonthlyAmounts[];
  total: Amounts;
}

export const useSalesStatement = (year: number) =>
  useQuery({
    queryKey: ["admin", "sales", "monthly", year],
    queryFn: () => http.get<SalesStatement>(`/admin/sales/monthly?year=${year}`),
    retry: false,
  });

export const statementCsvUrl = (year: number) => `/api/v1/admin/sales/monthly.csv?year=${year}`;

/** 화면의 쪽 나눔과 관계없이 기간의 모든 줄을 서버가 만들어 줌 */
export const ledgerCsvUrl = (period: Period) => `/api/v1/admin/sales/ledger.csv?${query(period)}`;
