import type { Metadata } from "next";
import { ComingSoon } from "../_components/ComingSoon";

export const metadata: Metadata = { title: "감사 기록 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="감사 기록"
      status="지금 있는 데이터로 만들 수 있어요. 관리자 작업 기록은 이미 남고 있어요."
      items={["누가, 언제, 무엇을 했는지 목록", "관리자, 작업 종류, 기간 필터", "개인정보 조회 기록 (남는지 확인 필요)"]}
    />
  );
}
