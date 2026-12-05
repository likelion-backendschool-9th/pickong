import type { Metadata } from "next";
import { ComingSoon } from "../../_components/ComingSoon";

export const metadata: Metadata = { title: "활성 · 재방문 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="활성 · 재방문"
      status="데이터를 모으는 중이에요. 며칠 쌓인 뒤 화면을 만들어요."
      items={["일간 · 주간 · 월간 활성 회원", "가입 주차별 재방문율", "비로그인과 회원 방문 비율"]}
    />
  );
}
