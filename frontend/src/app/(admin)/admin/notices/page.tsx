import type { Metadata } from "next";
import { ComingSoon } from "../_components/ComingSoon";

export const metadata: Metadata = { title: "약관 · 공지 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="약관 · 공지"
      status="약관은 지금 있는 데이터로 볼 수 있고, 공지는 서비스 기능이 먼저 필요해요."
      items={["약관 버전과 시행일", "회원 동의 현황", "공지 작성과 게시"]}
    />
  );
}
