import type { Metadata } from "next";
import { ComingSoon } from "../_components/ComingSoon";

export const metadata: Metadata = { title: "관리자 계정 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="관리자 계정"
      status="지금 있는 데이터로 만들 수 있어요."
      items={["관리자 계정 목록과 상태", "권한 (최고 관리자, 운영자, CS)", "계정 잠금과 마지막 로그인"]}
    />
  );
}
