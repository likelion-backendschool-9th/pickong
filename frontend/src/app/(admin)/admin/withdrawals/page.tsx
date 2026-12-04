import type { Metadata } from "next";
import { ComingSoon } from "../_components/ComingSoon";

export const metadata: Metadata = { title: "탈퇴 분석 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="탈퇴 분석"
      status="지금 있는 데이터로 만들 수 있어요."
      items={["탈퇴 사유별 건수", "월별 탈퇴 추이", "가입 대비 탈퇴 비율"]}
    />
  );
}
