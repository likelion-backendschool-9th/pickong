/** 한국 시각의 연월 (YYYY-MM) */
export const monthOf = (iso: string) => new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul" }).format(new Date(iso)).slice(0, 7);

/** 표 아래 합계. 크리에이터 몫은 판매에서 수수료를 뺀 값 */
export function totalsOf(rows: { salesAmount: number; fee: number; withholding: number; amount: number }[]) {
  const total = { salesAmount: 0, fee: 0, share: 0, withholding: 0, amount: 0 };
  for (const r of rows) {
    total.salesAmount += r.salesAmount;
    total.fee += r.fee;
    total.share += r.salesAmount - r.fee;
    total.withholding += r.withholding;
    total.amount += r.amount;
  }
  return total;
}
