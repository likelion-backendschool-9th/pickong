import type { Metadata } from "next";
import { ComingSoon } from "../../_components/ComingSoon";

export const metadata: Metadata = { title: "유입 분석 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="유입 분석"
      status="데이터를 모으는 중이에요. 며칠 쌓인 뒤 화면을 만들어요."
      items={["유입 출처별 방문 추이", "캠페인(utm_source)별 방문", "출처별 가입 전환"]}
    />
  );
}
