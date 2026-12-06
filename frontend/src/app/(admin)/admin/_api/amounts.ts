/** 매출과 정산이 함께 쓰는 금액 묶음. 규칙은 sales/_api/salesApi.ts의 집계 규칙을 따름 */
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
