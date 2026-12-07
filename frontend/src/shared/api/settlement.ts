export type SettlementStatus = "PENDING" | "CONFIRMED" | "HELD" | "PAID";

export const settlementLabels: Record<SettlementStatus, string> = {
  PENDING: "마감 완료",
  CONFIRMED: "확정",
  HELD: "보류",
  PAID: "지급 완료",
};

export interface SettlementPage<T> {
  items: T[];
  hasNext: boolean;
}

export interface SettlementAmount {
  id: string;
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

export interface SettlementSale {
  id: string;
  collectionId: string;
  collectionTitle: string;
  soldAt: string;
  amount: number;
  fee: number;
  net: number;
  refunded: boolean;
  refundStatus: string | null;
  settlementId: string | null;
  settlementStatus: SettlementStatus | null;
}
