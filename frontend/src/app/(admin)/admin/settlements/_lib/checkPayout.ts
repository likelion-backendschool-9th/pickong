/** 판매 - 수수료 - 원천징수가 지급액과 같은지 확인. 다르면 지급하지 않게 함 */
export const payoutMatches = (s: { salesAmount: number; fee: number; withholding: number; amount: number }) =>
  s.salesAmount - s.fee - s.withholding === s.amount;
