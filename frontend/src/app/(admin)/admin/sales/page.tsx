import type { Metadata } from "next";
import { ComingSoon } from "../_components/ComingSoon";

export const metadata: Metadata = { title: "매출 현황 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="매출 현황"
      status="서비스 기능이 먼저 필요해요. 구매와 결제 기록이 아직 없어요."
      items={["기간별 거래액과 수수료 수익", "컬렉션별, 크리에이터별 판매 순위", "환불률"]}
    />
  );
}
