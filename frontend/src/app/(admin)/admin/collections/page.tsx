import type { Metadata } from "next";
import { ComingSoon } from "../_components/ComingSoon";

export const metadata: Metadata = { title: "컬렉션 관리 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="컬렉션"
      status="컬렉션 관리 API가 아직 없어요. 계약을 정한 뒤 연결해요."
      items={[
        "컬렉션 목록: 제목, 소유자, 공개 범위, 가격, 판매 여부, 판매 수, 숨김 상태",
        "필터: 전체, 유료, 무료, 숨김, 판매 중지",
        "숨김과 숨김 해제, 판매 중지 (사유 필수, 감사 기록)",
        "상세: 장소 목록, 구매 수와 매출, 환불 대기, 신고 내역",
      ]}
    />
  );
}
